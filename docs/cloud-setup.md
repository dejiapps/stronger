# Set up your own cloud sync

The cloud server runs in your own Cloudflare account. This is done once, takes about 15 minutes, and needs only a browser: GitHub does the deploying. No file in this repo has to change, because the server finds its database by name.

Never paste a token into a chat, an issue or a commit. This repo is public.

## 1. Cloudflare: make the database

1. Sign in (or sign up) at [dash.cloudflare.com](https://dash.cloudflare.com) and confirm your email address.
2. Open **Workers & Pages**. If it asks you to choose a `workers.dev` subdomain, do. It becomes part of your server's address: `stronger-cloud.<subdomain>.workers.dev`.
3. Open **D1 SQL database** → **Create Database**, name it exactly `stronger`, and create it. Leave it empty: the first deploy adds the tables.

## 2. Cloudflare: get what GitHub needs

1. **Account ID**: press Search (Ctrl/Cmd + K) in the dashboard, type `Copy account ID` and select it.
2. **API token**: open **API tokens** → **Create Token** and start from the **Edit Cloudflare Workers** template. That template can't touch databases, so add one more permission: **Account → D1 → Edit**. Limit it to your own account, create it, and copy the token (it's shown once).

## 3. GitHub: add them as secrets

In this repo: **Settings → Secrets and variables → Actions → New repository secret**, twice:

| Name | Value |
|---|---|
| `CLOUDFLARE_ACCOUNT_ID` | the account ID |
| `CLOUDFLARE_API_TOKEN` | the API token |

## 4. GitHub: deploy

1. Open the **Actions** tab. On a fork, GitHub may first ask you to enable workflows.
2. **Deploy cloud** → **Run workflow**, on `master`.

It tests the server, creates the tables and puts the server online. Until step 5 it refuses every request for data, so nothing is exposed.

If only "Check the web app loads" fails the first time, a new address can be slow to start working: wait a few minutes and run it again.

## 5. Cloudflare: set the three access tokens

Make three different long random strings, for example with a password manager (40+ letters and digits) or by running `openssl rand -hex 32` three times. Save them in the password manager, as Cloudflare won't show them again.

In Cloudflare: **Workers & Pages** → **stronger-cloud** → **Settings** → **Variables and Secrets** → **Add**, type **Secret**, once for each, then **Deploy**:

| Name | Who uses it | What it can do |
|---|---|---|
| `SYNC_TOKEN` | the phone | read and sync everything |
| `READ_TOKEN` | the web app | read only |
| `EDIT_TOKEN` | Claude's stronger-data skill, and the web app when you want to change workouts and templates there | read, and make edits that can be undone |

Later deploys keep them. To replace one, edit it in the same place.

## 6. Connect

The server's address is on the **stronger-cloud** page in Cloudflare (it's hidden from GitHub's logs, which are public).

- **Phone**: Settings → Cloud sync, enter the address and `SYNC_TOKEN`, then Connect. The first sync uploads everything.
- **Web app**: open the address in a browser and enter `READ_TOKEN` to look, or `EDIT_TOKEN` to also change, add and delete past workouts and templates (each change can be undone, and reaches the phone on its next sync). It turns the phone's token away.
- **stronger-data skill** (optional), on a computer: create `cloud/.secrets`, which git ignores:

  ```
  URL=https://stronger-cloud.<subdomain>.workers.dev
  READ_TOKEN=...
  EDIT_TOKEN=...
  ```

  Where there's no such file, set the environment variables `STRONGER_URL`, `STRONGER_READ_TOKEN` and `STRONGER_WRITE_TOKEN` (the edit token) instead.
- **Claude apps** (optional), on the web and the phone: add the server as a connector with a fourth token. See [claude-connector.md](claude-connector.md).

## If the deploy fails

| Message | Fix |
|---|---|
| `repository secret … is not set` | Step 3: check the secret's name. |
| `Couldn't find a D1 DB named 'stronger'` | Step 1: the database is missing, has another name, or is in another account than `CLOUDFLARE_ACCOUNT_ID`. |
| `Authentication error` or a permission error | Step 2: the API token lacks D1 → Edit, or is for another account. |
| `You need to register a workers.dev subdomain` | Step 1: open Workers & Pages and choose one. |

## From a computer instead

With Node 22, this replaces steps 2 to 5 (`wrangler login` opens the browser):

```bash
cd cloud
npm ci
npx wrangler login
npx wrangler d1 create stronger   # unless you made it in step 1; if it offers to change wrangler.jsonc, say no
npm run deploy
npx wrangler secret put SYNC_TOKEN
npx wrangler secret put READ_TOKEN
npx wrangler secret put EDIT_TOKEN
```
