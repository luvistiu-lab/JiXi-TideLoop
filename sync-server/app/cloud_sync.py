"""
Real-Time WebSocket Broadcast Hub, LAN Discovery, and Serverless Cloud Adapters
(GitHub Gist & WebDAV for 坚果云 / Nextcloud / Alist).
"""
import base64
import json
import socket
from typing import Any, Dict, List, Set
from fastapi import WebSocket
import requests


class SyncHub:
    def __init__(self) -> None:
        self._connections: Dict[str, Set[WebSocket]] = {}

    async def connect(self, user_id: str, ws: WebSocket) -> None:
        await ws.accept()
        self._connections.setdefault(user_id, set()).add(ws)

    def disconnect(self, user_id: str, ws: WebSocket) -> None:
        conns = self._connections.get(user_id)
        if conns and ws in conns:
            conns.discard(ws)

    async def broadcast_sync(self, user_id: str, cursor: int, origin_device_id: str) -> None:
        conns = list(self._connections.get(user_id) or [])
        if not conns:
            return
        payload = json.dumps({
            "type": "sync_update",
            "serverCursor": cursor,
            "originDeviceId": origin_device_id,
        })
        for ws in conns:
            try:
                await ws.send_text(payload)
            except Exception:
                self.disconnect(user_id, ws)


sync_hub = SyncHub()


def get_lan_ips() -> List[str]:
    ips: List[str] = []
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        if ip and not ip.startswith("127."):
            ips.append(ip)
    except Exception:
        pass

    try:
        hostname = socket.gethostname()
        for info in socket.getaddrinfo(hostname, None, socket.AF_INET):
            ip = info[4][0]
            if ip and not ip.startswith("127.") and ip not in ips:
                ips.append(ip)
    except Exception:
        pass
    return ips


def _merge_snapshot(local_snapshot: Dict[str, Any], remote_snapshot: Dict[str, Any]) -> Dict[str, Any]:
    """LWW merge for cards, mediaSources, assessments, profile, and discipline."""
    if not remote_snapshot:
        return local_snapshot

    card_map: Dict[str, Dict[str, Any]] = {}
    for src in (remote_snapshot.get("cards") or []) + (local_snapshot.get("cards") or []):
        cid = src.get("id")
        if not cid:
            continue
        prev = card_map.get(cid)
        if not prev or (src.get("updatedAtMs") or 0) >= (prev.get("updatedAtMs") or 0):
            card_map[cid] = src

    media_map: Dict[str, Dict[str, Any]] = {}
    for src in (remote_snapshot.get("mediaSources") or []) + (local_snapshot.get("mediaSources") or []):
        mid = src.get("id")
        if not mid:
            continue
        prev = media_map.get(mid)
        if not prev or (src.get("updatedAtMs") or 0) >= (prev.get("updatedAtMs") or 0):
            media_map[mid] = src

    assess_map: Dict[str, Dict[str, Any]] = {}
    for src in (remote_snapshot.get("assessments") or []) + (local_snapshot.get("assessments") or []):
        aid = src.get("id")
        if not aid:
            continue
        prev = assess_map.get(aid)
        if not prev or (src.get("updatedAtMs") or 0) >= (prev.get("updatedAtMs") or 0):
            assess_map[aid] = src

    l_prof = local_snapshot.get("profile") or {}
    r_prof = remote_snapshot.get("profile") or {}
    merged_prof = l_prof if (l_prof.get("updatedAtMs") or 0) >= (r_prof.get("updatedAtMs") or 0) else r_prof

    l_disc = local_snapshot.get("discipline") or {}
    r_disc = remote_snapshot.get("discipline") or {}
    merged_disc = l_disc if (l_disc.get("updatedAtMs") or 0) >= (r_disc.get("updatedAtMs") or 0) else r_disc

    return {
        "version": 2,
        "cards": list(card_map.values()),
        "mediaSources": list(media_map.values()),
        "assessments": list(assess_map.values()),
        "profile": merged_prof,
        "discipline": merged_disc,
    }


def sync_github_gist(token: str, gist_id: str, local_snapshot: Dict[str, Any]) -> Dict[str, Any]:
    headers = {
        "Authorization": f"Bearer {token}",
        "Accept": "application/vnd.github+json",
    }
    filename = "lexiflow_cloud_v2.json"
    remote_snapshot = {}

    if gist_id:
        r = requests.get(f"https://api.github.com/gists/{gist_id}", headers=headers, timeout=15)
        r.raise_for_status()
        files = r.json().get("files") or {}
        if filename in files and files[filename].get("content"):
            remote_snapshot = json.loads(files[filename]["content"])

    merged = _merge_snapshot(local_snapshot, remote_snapshot)
    body = {
        "description": "LexiFlow v2 Cloud Sync Vault",
        "public": False,
        "files": {filename: {"content": json.dumps(merged, ensure_ascii=False)}},
    }

    if gist_id:
        r = requests.patch(f"https://api.github.com/gists/{gist_id}", headers=headers, json=body, timeout=15)
    else:
        r = requests.post("https://api.github.com/gists", headers=headers, json=body, timeout=15)
    r.raise_for_status()
    res_json = r.json()
    return {"gistId": res_json.get("id", gist_id), "merged": merged}


def sync_webdav(url: str, username: str, password: str, local_snapshot: Dict[str, Any]) -> Dict[str, Any]:
    target = url.rstrip("/")
    if not target.endswith(".json"):
        target = target + "/lexiflow_cloud_v2.json"
    auth_raw = base64.b64encode(f"{username}:{password}".encode("utf-8")).decode("ascii")
    headers = {"Authorization": f"Basic {auth_raw}"}

    remote_snapshot = {}
    r_get = requests.get(target, headers=headers, timeout=15)
    if r_get.status_code == 200 and r_get.text.strip():
        remote_snapshot = json.loads(r_get.text)
    elif r_get.status_code not in (404, 409):
        r_get.raise_for_status()

    merged = _merge_snapshot(local_snapshot, remote_snapshot)
    r_put = requests.put(
        target,
        headers={**headers, "Content-Type": "application/json"},
        data=json.dumps(merged, ensure_ascii=False).encode("utf-8"),
        timeout=15,
    )
    r_put.raise_for_status()
    return {"url": target, "merged": merged}
