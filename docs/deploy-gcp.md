# 部署到 Google Cloud：一台服务器放全部

> 五部分（网页、API、Worker、MySQL、Redis）都在一台 2 GB 内存的服务器上，用 Docker Compose 管理。
> 用的是 Google Cloud 免费试用（2026-12-25 查的[官网](https://docs.cloud.google.com/free/docs/free-cloud-features)）：送 $300，90 天内有效，试用期不扣费，到期后服务停止。
> 同一套脚本也能用在其他平台的 Ubuntu 服务器上。

## 结构

浏览器只和 Caddy 打交道。Caddy 是一个网页服务器，它发网页、自动申请 HTTPS 证书，并把 `/api` 开头的请求转给 API。MySQL 和 Redis 不对外开放。

网页和接口在同一个域名下，所以线上不需要 CORS。

## 创建服务器

打开 [Cloud Shell](https://shell.cloud.google.com)（Google 提供的网页终端），逐段粘贴。地区用 Oregon（us-west1），因为免费的小机型只在美国的三个地区有。

```bash
gcloud services enable compute.googleapis.com

# 固定公网 IP：以后换机型，网址也不变
gcloud compute addresses create mallpilot-ip --region=us-west1

# 对外只开 80 和 443；SSH 只允许从 Google 控制台的网页终端进来
gcloud compute firewall-rules create mallpilot-web --allow=tcp:80,tcp:443 --target-tags=mallpilot
gcloud compute firewall-rules update default-allow-ssh --source-ranges=35.235.240.0/20
```

```bash
cat > startup.sh <<'EOF'
#!/bin/bash
[ -d /opt/mallpilot ] || git clone --depth 1 https://github.com/yecao-dev/mallpilot /opt/mallpilot
/opt/mallpilot/deploy/server-setup.sh
EOF

gcloud compute instances create mallpilot \
  --zone=us-west1-b --machine-type=e2-small \
  --image-family=ubuntu-2404-lts-amd64 --image-project=ubuntu-os-cloud \
  --boot-disk-size=30GB --boot-disk-type=pd-standard \
  --address=mallpilot-ip --tags=mallpilot \
  --no-service-account --no-scopes \
  --metadata-from-file=startup-script=startup.sh
```

启动脚本每次开机都会运行，重复运行没有副作用。

## 网址

没有自己的域名时，网址是 `https://mallpilot-1-2-3-4.nip.io`，中间换成服务器的公网 IP。[nip.io](https://nip.io) 是一个免费服务，会把这种名字指向名字里的 IP。

## 试用到期之前

90 天到期后服务会停，30 天内不处理就会被删除。想继续开着，就要在到期前升级成付费账号，并把机型换成免费的 `e2-micro`（1 GB 内存）：

```bash
gcloud compute instances stop mallpilot --zone=us-west1-b
gcloud compute instances set-machine-type mallpilot --zone=us-west1-b --machine-type=e2-micro
gcloud compute instances start mallpilot --zone=us-west1-b
```

`e2-micro` 和 30 GB 标准硬盘在永久免费范围内，公网 IP 按 $0.005 一小时收费，每月约 $3.65。升级会开始计费，先想好再做。

## 检查

- 打开 `https://你的网址/actuator/health`，看到 `{"status":"UP"}`。
- 打开首页，两个浏览器走一遍：一个规划路线，另一个给 Cheesecake Factory 报 30+，前一个会收到提示。

## 更新版本

合并到 `main` 后，GitHub Actions 会跑测试并打包镜像。然后在控制台的服务器列表里点 SSH，打开网页终端，执行：

```bash
cd /opt/mallpilot && sudo git pull && sudo deploy/server-setup.sh
```

## 打开一句话输入

在服务器的 `/opt/mallpilot/deploy/.env` 里填 `ANTHROPIC_API_KEY`，再运行一次 `deploy/server-setup.sh`。它会花钱，先在 Claude Console 里设好每月上限。

## 出问题时先看这里

| 现象 | 怎么查 |
|---|---|
| 网页打不开 | 在服务器上运行 `sudo journalctl -u google-startup-scripts`，看安装记录 |
| 证书报错 | 80 或 443 没开，或公网 IP 变了。改 `deploy/.env` 里的 `SITE_ADDRESS`，再运行一次脚本 |
| 某个服务一直重启 | `cd /opt/mallpilot/deploy && sudo docker compose ps`，再看 `sudo docker compose logs api` |

## 实测

在本地把五个容器一共限制在 700 MB 内存里：能启动，两个浏览器的演示能走通，没有进程因为内存不足被杀。所以 2 GB 的服务器够用，脚本还会加 2 GB 交换空间兜底。
