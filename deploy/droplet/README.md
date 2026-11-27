# Deploying MiniPay on a DigitalOcean Droplet (Nginx + Docker + Supabase)

```
https://minipay.loopingbinary.com
   └─ Nginx on the droplet (picks the site by domain; other sites untouched)
        ├─ /api/*  → 127.0.0.1:8090  backend container  ──SSL──▶  Supabase Postgres (schema "minipay")
        └─ /*      → 127.0.0.1:3090  frontend container
```

The containers listen on `127.0.0.1` only, so they're reachable only through Nginx. (Docker's published ports
bypass UFW, so binding to localhost is what keeps them private.)

## 1. DNS
Add an **A record** `minipay` → the droplet's IP. Check from anywhere:
```bash
dig +short minipay.loopingbinary.com
```

## 2. Get the code on the droplet
```bash
ssh root@<DROPLET_IP>
```
```bash
git clone git@github.com:tatohmodest/minipay.git /opt/minipay
```
(The droplet needs an SSH key added to GitHub, under your account or as a read-only deploy key on the repo.)

## 3. Check the server (read-only)
```bash
cd /opt/minipay/deploy/droplet && ./check-server.sh
```
Install what's missing:
```bash
curl -fsSL https://get.docker.com | sudo sh
```
```bash
sudo apt update && sudo apt install -y certbot python3-certbot-nginx
```
If the droplet has 4 GB of RAM or less, add swap (building the images needs memory):
```bash
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile && echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## 4. Settings (`.env`)
Copy your prepared `.env` from your computer to the droplet (run this **on your computer**):
```bash
scp deploy/droplet/.env root@<DROPLET_IP>:/opt/minipay/deploy/droplet/.env
```
Or create it on the droplet from `.env.example`. Then lock it down:
```bash
chmod 600 /opt/minipay/deploy/droplet/.env
```
Supabase notes: use the **Session pooler** connection (IPv4). The direct `db.<ref>.supabase.co` host is IPv6-only
and unreachable from Docker on a droplet. Tables are created automatically in the `minipay` schema on first start.

## 5. Build and start
```bash
cd /opt/minipay/deploy/droplet && ./deploy.sh
```

## 6. Nginx site
```bash
sudo cp nginx/minipay.loopingbinary.com.conf /etc/nginx/sites-available/
```
```bash
sudo ln -s /etc/nginx/sites-available/minipay.loopingbinary.com.conf /etc/nginx/sites-enabled/
```
```bash
sudo nginx -t && sudo systemctl reload nginx
```
`nginx -t` checks every site first; if it reports an error, nothing changes.

## 7. HTTPS
```bash
sudo certbot --nginx -d minipay.loopingbinary.com
```

## 8. Check
```bash
curl -s https://minipay.loopingbinary.com/api/fees
```
Then open https://minipay.loopingbinary.com and sign up.

## Updates
- Automatic: push to `main` → `.github/workflows/deploy-droplet.yml` runs the tests, then SSHes in and runs
  `./deploy.sh` (setup at the top of that file).
- By hand: `cd /opt/minipay/deploy/droplet && ./deploy.sh`

## Everyday commands (in `/opt/minipay/deploy/droplet`)
| What | Command |
|---|---|
| Status | `docker compose ps` |
| Logs | `docker compose logs -f backend` |
| Restart | `docker compose restart backend` |
| Stop MiniPay | `docker compose down` |
| Memory/CPU | `docker stats --no-stream` |
| Backup now | `./backup-db.sh` (nightly: `30 2 * * * /opt/minipay/deploy/droplet/backup-db.sh >> /var/log/minipay-backup.log 2>&1`) |

## Troubleshooting
| Symptom | Fix |
|---|---|
| 502 Bad Gateway | a container is down or the port doesn't match → `docker compose ps`, then logs |
| Build "Killed" | out of memory → add swap (step 3) |
| Backend restarting | check `.env` (DB host/user/password) → `docker compose logs backend` |
| Logged out right after login | the site must be opened over **https** (step 7) |
| Certbot fails | DNS not pointing at the droplet yet, or port 80 blocked (`sudo ufw allow 'Nginx Full'`) |
