# Ask Claude about your workouts

The cloud server is also a connector for the Claude apps (web, desktop and phone). Once added, Claude can answer questions about your training and health data, and log, fix or remove workout data when you ask. Every change it makes is logged, can be undone, and reaches the phone on its next sync.

It needs the cloud server from [cloud-setup.md](cloud-setup.md), deployed from a version that has `cloud/worker/mcp.ts`.

## 1. Cloudflare: add the connector's token

The connector has its own token, `MCP_TOKEN`. It works only at `/mcp`, and the other three tokens don't work there, so it can be replaced without touching the phone. Until it's set, `/mcp` turns everyone away.

1. Make a long random string: a password manager's generator (40 or more letters and digits), or `openssl rand -hex 32`. It must be at least 32 characters; the server ignores a shorter one. Save it in the password manager.
2. In Cloudflare: **Compute** → **Workers & Pages** → **stronger-cloud** → **Settings** → **Variables and Secrets** → **Add**, type **Secret**, name `MCP_TOKEN`, paste the string, then **Deploy**.

Never paste the token into a chat, an issue or a commit. Anyone who has it can read and change your data.

## 2. Claude: add the connector

On the web or desktop app (it then shows up on the phone too):

1. Open [claude.ai/customize/connectors](https://claude.ai/customize/connectors) → **+ Add** → **Add custom connector**.
2. Name: `Stronger`. Address: your server's address with `/mcp` on the end, like `https://stronger-cloud.<subdomain>.workers.dev/mcp`.
3. Sign-in method: **API key**, sent as **Authorization: Bearer**. Paste the token.
4. Save, then switch it on in a chat with **+** → **Connectors**.

Try "How has my training gone this month?".

Claude asks before it uses a tool. `status`, `query`, `preview_edit` and `list_edits` only read, so allowing them always is safe. Keep `apply_edit` and `undo_edit` on "ask every time": those are the two that change data.

## What it can do

| Tool | What it does |
|---|---|
| `status` | When the phone last synced, today's date in your time zone, how much data there is |
| `query` | Reads anything with a read-only SQL query: workouts, sets, records, body measurements, sleep, steps, heart rate |
| `preview_edit` | Shows what a change would do, without saving |
| `apply_edit` | Saves a change to workouts, sets, exercises, templates, programs or measurements |
| `list_edits` | Lists past changes |
| `undo_edit` | Puts one change back |

Health Connect data (steps, sleep, heart rate, readings from a scale) can be read but not changed.

## Turning it off

Delete `MCP_TOKEN` in Cloudflare (or replace it, to lock out a token that got out) and remove the connector in Claude. A change you don't want is undone by asking Claude to list recent edits and undo it, or with the stronger-data skill's `undo`.
