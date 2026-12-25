#!/usr/bin/env bash
# Installs and starts MallPilot on a fresh Ubuntu server. Run again to update to the newest version.
#   sudo deploy/server-setup.sh [domain name]
# Without a domain name it uses mallpilot-<public ip>.nip.io, a free service that points such names at the ip in them.
set -euo pipefail
cd "$(dirname "$0")"

env_file=.env
if [[ ! -f $env_file ]]; then
  domain=${1:-}
  if [[ -z $domain ]]; then
    ip=$(curl -fsS --retry 5 https://checkip.amazonaws.com)
    domain=mallpilot-${ip//./-}.nip.io
  fi
  (umask 077; cat > "$env_file" <<EOF
SITE_ADDRESS=$domain
MYSQL_PASSWORD=$(openssl rand -hex 24)
ANTHROPIC_API_KEY=
EOF
  )
fi

# Memory is tight for two JVMs and MySQL; swap keeps a short peak from killing one of them.
if [[ ! -f /swapfile ]]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

if ! docker compose version >/dev/null 2>&1; then
  apt-get update
  DEBIAN_FRONTEND=noninteractive apt-get install -y docker.io docker-compose-v2 docker-buildx
fi

# Images are built by GitHub Actions. If one can't be downloaded, build it here, one at a time to save memory.
docker compose pull mysql redis
for service in api worker web; do
  docker compose pull "$service" || docker compose build "$service"
done
docker compose up -d --remove-orphans
docker image prune -f
