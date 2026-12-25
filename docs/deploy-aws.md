# 部署到 AWS：一台服务器放全部

> 五部分（网页、API、Worker、MySQL、Redis）都在一台 2 GB 内存的 EC2 服务器上，用 Docker Compose 管理。
> 用的是 AWS 免费账号（2026-12-25 查的官网）：送 $100 额度，最长 6 个月，额度用完或到期就停，升级到付费版之前不会收费。
> 同一套脚本也能用在其他平台的 Ubuntu 服务器上。

## 结构

浏览器只和 Caddy 打交道。Caddy 是一个网页服务器，它发网页、自动申请 HTTPS 证书，并把 `/api` 开头的请求转给 API。MySQL 和 Redis 不对外开放。

网页和接口在同一个域名下，所以线上不需要 CORS。

## 创建服务器

在 AWS 控制台右上角把地区选成 Oregon（us-west-2），进 EC2，点 Launch instance，填这些：

| 项目 | 填什么 |
|---|---|
| 系统 | Ubuntu Server 24.04 LTS，架构选 64-bit (Arm) |
| 大小 | `t4g.small`（2 GB 内存，在免费账号可用的机型里） |
| Key pair | 不需要 |
| 防火墙 | 对所有人开放 80 和 443；22 只对 EC2 Instance Connect 开放 |
| 磁盘 | 20 GB gp3 |
| Advanced details → User data | 下面的脚本 |

```bash
#!/bin/bash
git clone --depth 1 https://github.com/yecao-dev/mallpilot /opt/mallpilot
/opt/mallpilot/deploy/server-setup.sh
```

User data 会在服务器第一次开机时自动运行。22 端口的来源选名字里带 `ec2-instance-connect` 的 prefix list，这样只能从 AWS 控制台网页里登录服务器。

估算每月从额度里扣约 $17.5：服务器 $12.3，公网 IP $3.65，磁盘 $1.6。$100 大约够 5 个多月。

## 网址

没有自己的域名时，网址是 `https://mallpilot-1-2-3-4.nip.io`，中间换成服务器的公网 IP。[nip.io](https://nip.io) 是一个免费服务，会把这种名字指向名字里的 IP。AWS 自带的 `amazonaws.com` 地址申请不了免费证书，所以不能直接用。

**不要 Stop 服务器**：重新开机后公网 IP 会变，网址也跟着变。Reboot 不影响。

## 检查

- 打开 `https://你的网址/actuator/health`，看到 `{"status":"UP"}`。
- 打开首页，两个浏览器走一遍：一个规划路线，另一个给 Cheesecake Factory 报 30+，前一个会收到提示。

## 更新版本

合并到 `main` 后，GitHub Actions 会跑测试并打包镜像。然后在控制台选中服务器，点 Connect，用 EC2 Instance Connect 打开网页终端，执行：

```bash
cd /opt/mallpilot && sudo git pull && sudo deploy/server-setup.sh
```

## 打开一句话输入

在服务器的 `/opt/mallpilot/deploy/.env` 里填 `ANTHROPIC_API_KEY`，再运行一次 `deploy/server-setup.sh`。它会花钱，先在 Claude Console 里设好每月上限。

## 出问题时先看这里

| 现象 | 怎么查 |
|---|---|
| 网页打不开 | 看 `/var/log/cloud-init-output.log`，这是第一次开机的安装记录 |
| 证书报错 | 80 或 443 没开，或公网 IP 变了。改 `deploy/.env` 里的 `SITE_ADDRESS`，再运行一次脚本 |
| 某个服务一直重启 | `cd /opt/mallpilot/deploy && sudo docker compose ps`，再看 `sudo docker compose logs api` |

## 实测

在本地把五个容器一共限制在 700 MB 内存里：能启动，两个浏览器的演示能走通，没有进程因为内存不足被杀。所以 2 GB 的服务器够用，脚本还会加 2 GB 交换空间兜底。
