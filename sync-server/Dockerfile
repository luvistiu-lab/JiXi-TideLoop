FROM python:3.12-slim
WORKDIR /app
COPY sync-server/requirements.txt /app/sync-server/requirements.txt
RUN pip install --no-cache-dir -r /app/sync-server/requirements.txt
COPY sync-server /app/sync-server
COPY web-app/dist /app/web-app/dist
WORKDIR /app/sync-server
EXPOSE 8787
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8787"]
