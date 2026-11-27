#!/usr/bin/env bash
# Run this FIRST on the droplet. It only reads; it changes nothing.
# It tells you if there's enough memory/disk, whether Docker is installed, and whether ports 8090/3090 are free.
set -u
echo "== Memory (MiniPay needs about 1.2 GB free at runtime; building images needs more, or swap)"
free -h
echo
echo "== Swap (if 0B and RAM is small, create swap; see deploy/droplet/README.md)"
swapon --show || true
echo
echo "== Disk (images + database need about 3 GB)"
df -h /
echo
echo "== Docker"
if command -v docker >/dev/null; then docker --version; docker compose version; else echo "NOT INSTALLED -> curl -fsSL https://get.docker.com | sudo sh"; fi
echo
echo "== Are MiniPay's ports free? (no output under each = free)"
echo "-- 8090:"; sudo ss -tlnp | grep ':8090 ' || true
echo "-- 3090:"; sudo ss -tlnp | grep ':3090 ' || true
echo
echo "== Nginx"
nginx -v 2>&1 || echo "nginx not found"
sudo nginx -t 2>&1 | tail -2
echo
echo "== Existing Nginx sites (yours are safe; MiniPay only adds one file)"
ls -1 /etc/nginx/sites-enabled/ 2>/dev/null
echo
echo "== Certbot"
command -v certbot >/dev/null && certbot --version || echo "NOT INSTALLED -> sudo apt install -y certbot python3-certbot-nginx"
echo
echo "== Where does minipay.loopingbinary.com point? (should be this droplet's IP)"
getent hosts minipay.loopingbinary.com || echo "no DNS record yet"
echo "This droplet's public IP: $(curl -s -4 ifconfig.me || echo unknown)"
