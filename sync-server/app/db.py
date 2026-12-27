import os
import sqlite3
import time
from contextlib import contextmanager

DB_PATH = os.environ.get(
    "LEXIFLOW_DB_PATH",
    os.path.join(os.path.dirname(__file__), "..", "lexiflow_data.sqlite3"),
)

SCHEMA_SQL = """
PRAGMA journal_mode=WAL;
PRAGMA foreign_keys=ON;

CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    username TEXT UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    created_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS vocab_cards (
    id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    word TEXT NOT NULL,
    lemma TEXT DEFAULT '',
    phonetic TEXT DEFAULT '',
    phonetic_uk TEXT DEFAULT '',
    pos TEXT DEFAULT '',
    meaning TEXT NOT NULL,
    meaning_en TEXT DEFAULT '',
    sentence TEXT DEFAULT '',
    sentence_zh TEXT DEFAULT '',
    etymology TEXT DEFAULT '',
    collocations_json TEXT DEFAULT '[]',
    synonyms_json TEXT DEFAULT '[]',
    exam_tags_json TEXT DEFAULT '[]',
    cefr_level TEXT DEFAULT 'B2',
    deck_id TEXT DEFAULT 'custom',
    source_type TEXT NOT NULL DEFAULT 'manual',
    source_label TEXT DEFAULT '',
    source_url TEXT DEFAULT '',
    timestamp_sec REAL DEFAULT 0,
    fsrs_state TEXT NOT NULL DEFAULT 'new',
    stability REAL NOT NULL DEFAULT 1.0,
    difficulty REAL NOT NULL DEFAULT 5.0,
    reps INTEGER NOT NULL DEFAULT 0,
    lapses INTEGER NOT NULL DEFAULT 0,
    elapsed_days REAL NOT NULL DEFAULT 0,
    scheduled_days REAL NOT NULL DEFAULT 0,
    due_at_ms INTEGER NOT NULL,
    last_reviewed_at_ms INTEGER NOT NULL,
    created_at_ms INTEGER NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    version INTEGER NOT NULL DEFAULT 1,
    deleted_at_ms INTEGER,
    starred INTEGER NOT NULL DEFAULT 0,
    notes TEXT DEFAULT '',
    origin_device_id TEXT NOT NULL DEFAULT 'unknown',
    sync_cursor INTEGER NOT NULL,
    PRIMARY KEY (user_id, id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_vocab_user_cursor ON vocab_cards(user_id, sync_cursor);
CREATE INDEX IF NOT EXISTS idx_vocab_user_due ON vocab_cards(user_id, due_at_ms);

CREATE TABLE IF NOT EXISTS review_logs (
    id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    card_id TEXT NOT NULL,
    rating INTEGER NOT NULL,
    mode TEXT NOT NULL DEFAULT 'card',
    elapsed_ms INTEGER NOT NULL DEFAULT 0,
    stability_before REAL NOT NULL DEFAULT 1.0,
    stability_after REAL NOT NULL DEFAULT 1.0,
    difficulty_after REAL NOT NULL DEFAULT 5.0,
    retrievability REAL NOT NULL DEFAULT 0.9,
    reviewed_at_ms INTEGER NOT NULL,
    origin_device_id TEXT NOT NULL DEFAULT 'unknown',
    sync_cursor INTEGER NOT NULL,
    PRIMARY KEY (user_id, id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_logs_user_cursor ON review_logs(user_id, sync_cursor);

CREATE TABLE IF NOT EXISTS user_profiles (
    user_id TEXT PRIMARY KEY,
    cefr_level TEXT NOT NULL DEFAULT 'B1',
    ability_theta REAL NOT NULL DEFAULT 0.0,
    estimated_vocab INTEGER NOT NULL DEFAULT 3500,
    target_exam TEXT NOT NULL DEFAULT 'IELTS',
    daily_new_goal INTEGER NOT NULL DEFAULT 10,
    daily_review_goal INTEGER NOT NULL DEFAULT 30,
    desired_retention REAL NOT NULL DEFAULT 0.9,
    known_words_json TEXT NOT NULL DEFAULT '[]',
    subscribed_decks_json TEXT NOT NULL DEFAULT '[]',
    updated_at_ms INTEGER NOT NULL,
    version INTEGER NOT NULL DEFAULT 1,
    sync_cursor INTEGER NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS assessments (
    id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    theta REAL NOT NULL,
    se REAL NOT NULL,
    cefr_level TEXT NOT NULL,
    estimated_vocab INTEGER NOT NULL,
    dimensions_json TEXT NOT NULL DEFAULT '{}',
    exam_readiness_json TEXT NOT NULL DEFAULT '{}',
    total_questions INTEGER NOT NULL DEFAULT 0,
    correct_count INTEGER NOT NULL DEFAULT 0,
    created_at_ms INTEGER NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    origin_device_id TEXT NOT NULL DEFAULT 'unknown',
    sync_cursor INTEGER NOT NULL,
    PRIMARY KEY (user_id, id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_assess_user_cursor ON assessments(user_id, sync_cursor);

CREATE TABLE IF NOT EXISTS media_sources (
    id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    title TEXT NOT NULL,
    source_type TEXT NOT NULL DEFAULT 'web',
    source_url TEXT DEFAULT '',
    thumbnail_url TEXT DEFAULT '',
    full_text TEXT NOT NULL DEFAULT '',
    segments_json TEXT NOT NULL DEFAULT '[]',
    worthy_words_json TEXT NOT NULL DEFAULT '[]',
    cefr_avg TEXT DEFAULT 'B2',
    created_at_ms INTEGER NOT NULL,
    updated_at_ms INTEGER NOT NULL,
    deleted_at_ms INTEGER,
    origin_device_id TEXT NOT NULL DEFAULT 'unknown',
    sync_cursor INTEGER NOT NULL,
    PRIMARY KEY (user_id, id),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_media_user_cursor ON media_sources(user_id, sync_cursor);

CREATE TABLE IF NOT EXISTS discipline_states (
    user_id TEXT PRIMARY KEY,
    hp INTEGER NOT NULL DEFAULT 100,
    max_hp INTEGER NOT NULL DEFAULT 100,
    streak INTEGER NOT NULL DEFAULT 1,
    coins INTEGER NOT NULL DEFAULT 200,
    shields INTEGER NOT NULL DEFAULT 1,
    contract TEXT NOT NULL DEFAULT 'standard',
    daily_goal INTEGER NOT NULL DEFAULT 10,
    reviewed_today INTEGER NOT NULL DEFAULT 0,
    consecutive_good INTEGER NOT NULL DEFAULT 0,
    penalty_active INTEGER NOT NULL DEFAULT 0,
    penalty_done INTEGER NOT NULL DEFAULT 0,
    theme TEXT NOT NULL DEFAULT 'default',
    unlocked_themes TEXT NOT NULL DEFAULT '["default"]',
    achievements_json TEXT NOT NULL DEFAULT '[]',
    total_study_minutes INTEGER NOT NULL DEFAULT 0,
    updated_at_ms INTEGER NOT NULL,
    version INTEGER NOT NULL DEFAULT 1,
    sync_cursor INTEGER NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS dictionary_cache (
    word TEXT PRIMARY KEY,
    data_json TEXT NOT NULL,
    updated_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS sync_counters (
    user_id TEXT PRIMARY KEY,
    cursor INTEGER NOT NULL DEFAULT 0
);
"""

MIGRATIONS = {
    "vocab_cards": [
        ("lemma", "TEXT DEFAULT ''"),
        ("phonetic_uk", "TEXT DEFAULT ''"),
        ("pos", "TEXT DEFAULT ''"),
        ("meaning_en", "TEXT DEFAULT ''"),
        ("etymology", "TEXT DEFAULT ''"),
        ("collocations_json", "TEXT DEFAULT '[]'"),
        ("synonyms_json", "TEXT DEFAULT '[]'"),
        ("exam_tags_json", "TEXT DEFAULT '[]'"),
        ("cefr_level", "TEXT DEFAULT 'B2'"),
        ("deck_id", "TEXT DEFAULT 'custom'"),
        ("timestamp_sec", "REAL DEFAULT 0"),
        ("fsrs_state", "TEXT NOT NULL DEFAULT 'new'"),
        ("elapsed_days", "REAL NOT NULL DEFAULT 0"),
        ("scheduled_days", "REAL NOT NULL DEFAULT 0"),
        ("starred", "INTEGER NOT NULL DEFAULT 0"),
        ("notes", "TEXT DEFAULT ''"),
    ],
    "discipline_states": [
        ("achievements_json", "TEXT NOT NULL DEFAULT '[]'"),
        ("total_study_minutes", "INTEGER NOT NULL DEFAULT 0"),
    ],
}


def get_db_path() -> str:
    return os.environ.get("LEXIFLOW_DB_PATH", DB_PATH)


def _apply_migrations(conn: sqlite3.Connection) -> None:
    for table, columns in MIGRATIONS.items():
        existing = {
            row[1]
            for row in conn.execute(f"PRAGMA table_info({table})").fetchall()
        }
        for col_name, col_def in columns:
            if col_name not in existing:
                conn.execute(f"ALTER TABLE {table} ADD COLUMN {col_name} {col_def}")


def init_db() -> None:
    path = get_db_path()
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    conn = sqlite3.connect(path)
    try:
        conn.executescript(SCHEMA_SQL)
        _apply_migrations(conn)
        conn.commit()
    finally:
        conn.close()


@contextmanager
def get_conn():
    conn = sqlite3.connect(get_db_path(), check_same_thread=False)
    conn.row_factory = sqlite3.Row
    try:
        yield conn
        conn.commit()
    finally:
        conn.close()


def next_cursor(conn: sqlite3.Connection, user_id: str) -> int:
    conn.execute("INSERT OR IGNORE INTO sync_counters (user_id, cursor) VALUES (?, 0)", (user_id,))
    conn.execute("UPDATE sync_counters SET cursor = cursor + 1 WHERE user_id = ?", (user_id,))
    row = conn.execute("SELECT cursor FROM sync_counters WHERE user_id = ?", (user_id,)).fetchone()
    return int(row["cursor"])


def current_cursor(conn: sqlite3.Connection, user_id: str) -> int:
    row = conn.execute("SELECT cursor FROM sync_counters WHERE user_id = ?", (user_id,)).fetchone()
    return int(row["cursor"]) if row else 0


def now_ms() -> int:
    return int(time.time() * 1000)
