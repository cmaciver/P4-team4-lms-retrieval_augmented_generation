# P4 RAG assistant

Answers LMS questions from approved documents, with sources. Needs Python 3.12 or newer.

## Set up

Run these from `p4-rag-assistant`.

Windows PowerShell:

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
Copy-Item .env.example .env
```

macOS/Linux:

```bash
python -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
cp .env.example .env
```

Set `JWT_SECRET` in `.env` to the same value as `JWT_SECRET` in `infrastructure/docker/.env`. The app won't
start without it.

## Run

```
python -m uvicorn app.main:app --reload
```

- Health: http://localhost:8000/health
- API docs: http://localhost:8000/docs (off when `APP_ENV=production`)

## Check

```
python -m ruff check .
python -m ruff format --check .
python -m mypy
python -m pytest
```

## Shared contracts

`app/contracts.py` holds the types, protocols and fakes that the modules share. Write your module against
the protocols, and use the fakes for the parts that aren't built yet. Tell the team before changing a protocol.
