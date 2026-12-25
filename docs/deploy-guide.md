# 部署指南（备选）：Railway + Vercel

> 现在用的是 [Azure 方案](deploy-azure.md)，这份只在 Azure 用不了时参考。

> 后端（API、Worker、MySQL、Redis）放 Railway，前端放 Vercel。全程点网页，大约 30 分钟。
> 这套配置已经在本地按线上的样子跑通（MySQL 9、带密码的 Redis、前后端不同域名），但还没在真的 Railway 上跑过。按钮位置以官网当前页面为准，对不上就截图问 Claude。

## 先看费用（2026-12-24 查的官网价格）

| | 费用 |
|---|---|
| Vercel Hobby | 免费，个人项目够用 |
| Railway 试用 | 不用绑信用卡。送 $5 额度，**从注册起 30 天内有效**，用完或到期服务就停 |
| Railway Hobby | 每月 $5，含 $5 用量，超出的部分按用量另收 |

本地实测，四个服务空闲时一共占约 1.1 GB 内存。Railway 内存是 $10/GB/月，所以**一直开着大约每月 $11 到 $12**（估算，以账单为准）。想省钱：

- **不单独开 Worker**：省约 $2.5。跳过第 3 步，并把 API 的 `MALLPILOT_WORKER_IN_PROCESS` 设成 `true`。
- **不面试的时候停掉服务**，要用时再重新部署。

**现在的计划**：只用试用额度跑通并录好演示视频，录完就停掉，不升级付费。因为 30 天从注册开始算，等有空一口气做完再注册。以后要升级时，先在 Railway 的用量设置里设一个每月上限。

试用版每个项目最多 5 个服务，我们用 4 个；每个服务最多 1 GB 内存，够用。

## 第 1 步：建数据库

1. 打开 [railway.com](https://railway.com)，用 GitHub 登录，新建一个空项目。
   登录后看一眼试用类型：Railway 会自动检查你的 GitHub 账号，显示 Limited Trial 的话对外网络受限，先到 railway.com/verify 验证。
2. 在项目里添加 MySQL，再添加 Redis。服务名保持默认的 `MySQL` 和 `Redis`，下面的变量要用到。

## 第 2 步：部署 API

1. 添加服务，选 GitHub 仓库 `yecao-dev/mallpilot`，服务改名为 `api`。Root Directory 不要填。
2. 在 `api` 的 Variables 里用原始编辑模式粘贴：

```
RAILWAY_DOCKERFILE_PATH=deploy/api.Dockerfile
MYSQL_HOST=${{MySQL.MYSQLHOST}}
MYSQL_PORT=${{MySQL.MYSQLPORT}}
MYSQL_USER=${{MySQL.MYSQLUSER}}
MYSQL_PASSWORD=${{MySQL.MYSQLPASSWORD}}
MYSQL_DATABASE=${{MySQL.MYSQLDATABASE}}
REDIS_HOST=${{Redis.REDISHOST}}
REDIS_PORT=${{Redis.REDISPORT}}
REDIS_PASSWORD=${{Redis.REDISPASSWORD}}
MALLPILOT_WORKER_IN_PROCESS=false
MALLPILOT_HEALTH_DETAILS=never
MALLPILOT_CLIENT_IP_HEADER=X-Real-IP
```

   `${{MySQL.MYSQLHOST}}` 的意思是「去 MySQL 那个服务里取它的地址」，不用自己抄密码。

3. 在 Settings 里：Healthcheck Path 填 `/actuator/health`；Networking 里点 Generate Domain，得到类似 `https://xxx.up.railway.app` 的地址，记下来。
4. 部署。打开 `https://xxx.up.railway.app/actuator/health`，看到 `{"status":"UP"}` 就成功了。

## 第 3 步：部署 Worker

1. 再添加一个服务，还是同一个仓库，改名为 `worker`。
2. 变量和 API 前 9 行一样，只把第一行换成 `RAILWAY_DOCKERFILE_PATH=deploy/worker.Dockerfile`，后面 3 行 `MALLPILOT_` 开头的不用。
3. 不要生成域名，也不要填 Healthcheck：Worker 没有网页接口。

日志里如果刚开始有几条 `Table ... doesn't exist`，是 API 还没建好表，建好后会自己恢复。

## 第 4 步：部署前端

1. 打开 [vercel.com](https://vercel.com)，用 GitHub 登录，导入 `mallpilot` 仓库。
2. **Root Directory 选 `web`**，框架会自动识别成 Vite。
3. 环境变量加一条：`VITE_API_BASE_URL` = 第 2 步记下的 API 地址。
4. 部署，得到类似 `https://mallpilot-xxx.vercel.app` 的地址。

## 第 5 步：让 API 放行前端

回到 Railway 的 `api`，加一条变量，填 Vercel 的地址，**结尾不要带 `/`**：

```
MALLPILOT_ALLOWED_ORIGINS=https://mallpilot-xxx.vercel.app
```

重新部署 `api`。没有这一步，网页能打开，但地图和路线都加载不出来。

## 第 6 步：验收

- [ ] 电脑打开网页，看到地图。
- [ ] 点「70 minutes: headphones, then food」，出现路线。
- [ ] 手机也打开网页，给 Cheesecake Factory 点 30+，几秒后电脑上出现提示。
- [ ] 点 Replan，晚饭换到 Nordstrom Grill。

## 可选：打开一句话输入

给 `api` 加 `ANTHROPIC_API_KEY`。它会花钱，所以先在 Claude Console 里设好每月上限。程序自带限制：每个 IP 每天 5 次，全站每天 200 次。**key 只能放在 Railway 的 `api` 变量里**，不要放进 Vercel，也不要提交到 GitHub。

## 出问题时先看这里

| 现象 | 多半是 |
|---|---|
| 网页打开了但没有地图，控制台写 CORS | 第 5 步的地址不对，或结尾多了 `/`，或还没重新部署 |
| 改了 `VITE_API_BASE_URL` 没效果 | 它在打包时写进网页，要在 Vercel 重新部署一次 |
| 上报后一直是「未知」 | Worker 没在跑，或 `MALLPILOT_WORKER_IN_PROCESS` 设错了 |
| API 启动失败，提示连不上数据库 | 数据库服务名不是 `MySQL` / `Redis`，变量引用取不到值 |

## 已知的限制

上报接口按浏览器里的匿名 id 限流，有人故意每次换 id 就能绕过。demo 够用；真要对外运营，得加登录或按 IP 限流。
