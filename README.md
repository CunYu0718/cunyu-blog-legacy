# 村雨 · 计算机学习手记

一个专注个人计算机学习经验分享的前后端分离博客：Vue 3 + Vite 前端、Spring Boot 3 后端、MySQL 8 数据库和 Nginx HTTPS 网关。

当前维护优先级、最近验证基线和后续低优先级建议见 [`MAINTENANCE.md`](MAINTENANCE.md)。
本轮与 WordPress.com、Ghost、Medium、Substack 的能力取舍见 [`COMPETITIVE_REVIEW.md`](COMPETITIVE_REVIEW.md)。

## 已实现功能

- 文章：草稿、定时发布、精选、软删除、永久删除、友好 slug、上一篇/下一篇、相关推荐、年月归档及作者归档
- 编辑：Markdown/GFM、代码高亮、目录、图片上传、本地与云端自动保存、历史版本恢复、发布检查及搜索分享预览
- 阅读：首页分页与全文搜索、分类/标签归档、阅读量去重、阅读进度、设备端续读、分享/复制/打印、代码复制、图片放大、深色模式与响应式导航
- 互动：评论功能已关闭，仅保留需要登录的文章点赞与收藏；旧版本评论数据仍保留在数据库和个人数据导出中
- 会员：访客开放注册；启用账号邮件后需先获取并填写六位邮箱验证码，校验通过后完成注册并登录，支持个人资料、点赞、收藏、个人中心与账号注销
- 管理：仅 `ADMIN` 可以编写、编辑和发布文章；后台保留用户、角色、会话、审计日志、阅读趋势表格及 CSV 导出
- 安全：邮箱验证与密码找回、密码哈希、账号与 IP 登录限流、TOTP 双因素认证及恢复码、安全 Cookie、会话撤销
- 订阅：新邮件订阅已关闭，仅保留无表单、无需邮箱的 RSS；旧版本退订链接仍可使用
- 发现：服务端可读文章内容、动态 SEO、独立归档页、文章及面包屑结构化数据、分片 `sitemap.xml`、canonical、404 页面
- 运维：Flyway 数据库迁移、30 天阅读趋势、TLS、Nginx 限流、数据库与上传文件加密备份、内容发现端点健康检查、Webhook 告警与自动回滚发布

## 本地开发

需要 JDK 17+、Maven、Node.js 20+ 和 MySQL 8。

```bash
mysql -uroot -e "CREATE DATABASE IF NOT EXISTS blog CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
mysql -uroot -e "CREATE USER IF NOT EXISTS 'blog_user'@'localhost' IDENTIFIED BY 'blog_password'"
mysql -uroot -e "GRANT ALL PRIVILEGES ON blog.* TO 'blog_user'@'localhost'"

cd backend
mvn spring-boot:run

cd ../frontend
npm install
npm run dev
```

前端默认运行于 `http://localhost:5173`，开发代理会把 `/api` 转发到 `http://localhost:8080`。后端数据库配置可以通过以下环境变量覆盖：

```bash
export BLOG_DB_URL='jdbc:mysql://127.0.0.1:3306/blog?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
export BLOG_DB_USERNAME='blog_user'
export BLOG_DB_PASSWORD='replace-me'
```

首次启动且用户表为空时会创建管理员。请通过 `BLOG_ADMIN_PASSWORD` 显式配置高强度初始密码；如果未配置，应用会在服务日志中输出一次性随机密码。项目不再使用公开的默认管理员密码。

## 主要接口

- `GET /api/posts`：公开文章分页、搜索与分类/标签筛选
- `GET /api/posts/{id-or-slug}`：文章详情
- `GET /api/posts/archives`、`/archives/{year}/{month}`、`/authors/{name}`：时间与作者归档
- `GET /api/posts/stats`、`/featured`、`/categories`、`/tags`
- `/api/posts/{id}/comments` 与 `/api/admin/comments`：默认不注册，评论功能关闭
- `POST /api/subscriptions`：新订阅固定返回暂未开放；`confirm|unsubscribe` 仅兼容旧版本链接
- `POST /api/auth/login`、`GET /api/auth/me`、`POST /api/auth/logout`
- `POST /api/auth/registration/email-code`：向尚未注册的邮箱发送 10 分钟有效的六位注册验证码
- `POST /api/auth/register`：校验邮箱验证码后创建普通用户、标记邮箱已验证并登录
- `POST /api/auth/email/verification/resend|verify`：匿名重发验证邮件与验证令牌提交
- `GET|DELETE /api/auth/sessions`：会话管理
- `POST /api/auth/totp/setup|enable`、`DELETE /api/auth/totp`：双因素认证
- `/api/admin/posts`：文章、版本与草稿管理
- `/api/admin/taxonomy`、`/audit`、`/stats`、`/stats/analytics`
- `/api/users`：管理员用户管理
- `/api/account`：普通用户资料、收藏、数据导出和账号注销
- `/api/posts/{id}/like|bookmark|engagement`：文章点赞、收藏与互动状态
- `GET /actuator/health`：服务健康检查

文章、草稿、修订、分类和标签写接口仅允许 `ADMIN`；历史 `EDITOR` 角色仍可进入后台查看信息，但不能编写或发布内容，`VIEWER` 同样只读。

## 生产配置

生产环境变量模板位于 `deploy/blog.env.example`。复制到 `/etc/blog/blog.env` 后至少替换数据库密码、管理员密码和独立备份密钥，并将文件权限设为 `0600`：

```bash
install -d -m 0700 /etc/blog
install -m 0600 deploy/blog.env.example /etc/blog/blog.env
```

评论控制器通过 `blog.comments.enabled=false` 固定关闭，旧评论表仅用于历史数据兼容。账号邮箱验证码与密码找回由 `BLOG_ACCOUNT_EMAIL_ENABLED` 单独控制；启用时必须同时配置可投递的 SMTP 主机、端口、账号、授权码和发件地址。注册验证码使用 BCrypt 哈希保存，10 分钟失效并限制请求与尝试次数，校验成功后立即删除。`blog.newsletter.enabled=false` 固定关闭新的邮件订阅，公开更新仅通过 RSS 提供。生产环境应在 SMTP 投递验证通过后启用账号邮件能力。

设置 `BLOG_ALERT_WEBHOOK` 后，五分钟一次的端到端健康检查会在故障和恢复时发送 Webhook，备份任务失败也会发送告警。Webhook 接收端需接受 `{"text":"..."}` JSON；未配置时仍会保留 systemd 失败状态和日志。

正式发布：

```bash
sudo ./deploy/deploy.sh
```

发布脚本会构建并测试前后端、创建低权限 `blog` 系统用户、写入不可变版本目录、原子切换 `current` 链接、安装 systemd/Nginx 配置，并检查后端、首页、归档、站点地图及站内 404 语义；失败时会自动切回上一版本。TLS 证书应位于 `/etc/letsencrypt/live/cunyu.xyz/`。

后端仅监听 `127.0.0.1:8080`，Nginx 对外提供 HTTPS。上传文件写入 `backend/uploads`，其他应用目录对后端进程只读。

## 备份与恢复

`blog-backup.timer` 每天凌晨生成包含数据库和上传图片的 AES-256 加密备份，默认保留 14 天。备份写入前会生成并验证校验和：

```bash
sudo systemctl list-timers blog-backup.timer
sudo ./deploy/backup.sh
```

恢复会覆盖当前数据库和上传图片，因此必须显式确认。脚本会先完整校验并预备恢复内容，停止后端，生成恢复前数据库快照，再导入数据库并原子切换上传目录；任一步骤失败都会自动恢复数据库和上传目录并重启原服务。脚本兼容旧的数据库单文件备份；恢复新版完整备份成功后仍会保留恢复前的上传目录：

```bash
sudo env CONFIRM_RESTORE=yes ./deploy/restore-backup.sh /var/backups/cunyu-blog/blog-YYYYMMDD-HHMMSS.tar.gz.enc
```

## 验证

```bash
cd backend && mvn test
cd ../frontend && npm run verify
cd .. && ./deploy/restore-backup-test.sh
sudo ./deploy/integration-check.sh
```

`npm run verify` 同时执行构建体积预算，限制总体积、JavaScript、CSS、单个脚本和单张图片，避免静态资源在后续修改中无意膨胀。恢复测试只使用临时目录和模拟数据库命令，覆盖成功切换与失败回滚。联调脚本会在隔离的临时数据库和 `18080` 端口验证迁移、健康检查、分页、评论端点关闭、站点地图索引与分片、RSS 及文章结构化数据，不改动生产库。

首屏性能回归会自行启动本地生产预览，并在关闭缓存的 Fast 3G 条件下约束 FCP、LCP、CLS、主线程阻塞、资源体积和请求数量：

```bash
npm --prefix frontend run test:e2e:performance
```

启动本地前端后，可单独检查公共流程、故障降级状态和 WCAG 2.1 A/AA（含浅色、深色与移动端）：

```bash
BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:public
BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:resilience
BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:a11y
BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:navigation
BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:visual
```

导航回归覆盖公共核心页面和归档页的内部链接、跳过链接、移动菜单键盘操作、减少动态效果偏好，以及桌面端和移动端的关键视觉布局契约。

像素级视觉回归使用固定接口数据检查桌面首页、桌面登录页和深色移动导航，并分别保留 Chrome、Firefox 与 WebKit 基线。确认预期视觉调整后，可显式更新相应基线；测试失败时，实际截图和差异图会写入已忽略的 `frontend/test-results/`：

```bash
UPDATE_VISUAL_BASELINES=true BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:visual
UPDATE_VISUAL_BASELINES=true BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:visual:firefox
UPDATE_VISUAL_BASELINES=true BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run test:e2e:visual:webkit
```

站点图标由现有页头品牌标记生成。修改品牌标记后，可在本地前端运行时重新生成 64×64 favicon、180×180 Apple Touch Icon，以及 192/512 像素设备图标：

```bash
BLOG_BASE_URL=http://127.0.0.1:5173 npm --prefix frontend run generate:favicon
```

首次运行 Firefox 与 WebKit 兼容性和视觉回归前，需要安装与当前 Playwright 版本匹配的测试运行时。Linux 首次运行 WebKit 时还需安装它的系统依赖：

```bash
npm --prefix frontend exec playwright -- install firefox webkit
npm --prefix frontend exec playwright -- install-deps webkit
```

如需同时检查已登录后台的桌面端和移动端，可先在另一个终端启动指向临时后端端口的前端，再启用浏览器联调：

```bash
cd frontend
BLOG_API_TARGET=http://127.0.0.1:18080 npm run dev -- --host 127.0.0.1 --port 15174

# 另一个终端
sudo env BLOG_INTEGRATION_BROWSER=true ./deploy/integration-check.sh
```

浏览器联调会在临时数据库中创建并提升测试账号，不需要真实管理员凭据；它会执行 Chrome、Firefox 与 WebKit 公共流程、图片灯箱键盘交互、像素基线、Fast 3G 首屏性能预算、故障降级、链接与键盘、浅色/深色无障碍，以及后台桌面端和移动端检查，结束时自动删除临时数据库。
