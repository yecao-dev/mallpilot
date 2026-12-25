# 部署到 Azure：一台虚拟机放全部

> 五部分（网页、API、Worker、MySQL、Redis）都在一台 1 GB 内存的虚拟机上，用 Docker Compose 管理。
> 为什么选 Azure 学生版：不要信用卡，额度用完只会停机。

## 结构

浏览器只和 Caddy 打交道。Caddy 是一个网页服务器，它发网页、自动申请 HTTPS 证书，并把 `/api` 开头的请求转给 API。MySQL 和 Redis 不对外开放。

网页和接口在同一个域名下，所以线上不需要 CORS。

## 创建虚拟机

在 Azure 门户里新建虚拟机，填这些：

| 项目 | 填什么 |
|---|---|
| 系统 | Ubuntu Server 24.04 LTS |
| 大小 | 标着「免费服务」的 1 GB 机型，如 B2ats v2、B1s 或 B2pts v2（Arm） |
| 登录方式 | SSH 公钥 |
| 开放端口 | 只开 80 和 443，不开 22 |
| 磁盘 | 64 GB Premium SSD（P6，在免费范围内） |
| 高级 → 自定义数据 | 下面的脚本 |

```bash
#!/bin/bash
git clone --depth 1 https://github.com/yecao-dev/mallpilot /opt/mallpilot
/opt/mallpilot/deploy/server-setup.sh 你的名字.地区.cloudapp.azure.com
```

「自定义数据」会在机器第一次开机时自动运行。建好以后，在公网 IP 的配置里把 DNS 名称标签设成上面用的「你的名字」。

## 检查

- 打开 `https://你的域名/actuator/health`，看到 `{"status":"UP"}`。
- 打开首页，两个浏览器走一遍：一个规划路线，另一个给 Cheesecake Factory 报 30+，前一个会收到提示。

## 更新版本

合并到 `main` 后，GitHub Actions 会跑测试并打包镜像。然后在门户的「运行命令」里执行：

```bash
cd /opt/mallpilot && git pull && deploy/server-setup.sh
```

## 打开一句话输入

在服务器的 `/opt/mallpilot/deploy/.env` 里填 `ANTHROPIC_API_KEY`，再运行一次 `deploy/server-setup.sh`。它会花钱，先在 Claude Console 里设好每月上限。

## 出问题时先看这里

| 现象 | 怎么查 |
|---|---|
| 网页打不开 | 看 `/var/log/cloud-init-output.log`，这是第一次开机的安装记录 |
| 证书报错 | DNS 名称标签没设对，或 80、443 没开。Caddy 会自己重试 |
| 某个服务一直重启 | `cd /opt/mallpilot/deploy && docker compose ps`，再看 `docker compose logs api` |

## 实测

在本地把五个容器限制在 700 MB 内存里（1 GB 机器大约能留给它们这么多）：能启动，两个浏览器的演示能走通，没有进程因为内存不足被杀。真机上还有 2 GB 交换空间兜底。
