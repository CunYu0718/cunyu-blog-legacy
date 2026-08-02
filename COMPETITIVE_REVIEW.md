# 博客平台能力对比与本轮路线

复查日期：2026-08-02

## 参考平台

| 平台 | 值得借鉴的能力 | 本站现状 | 本轮决定 |
| --- | --- | --- | --- |
| WordPress.com | 相关文章、作者信息、分享按钮、双重确认邮件订阅 | 已有相关文章与订阅，作者发现和分享入口不足 | 补作者归档、分享/打印与订阅回访入口 |
| Ghost | 作者档案、置顶评论、发布检查、文章与站点分析、受众反馈 | 已有角色、评论审核、版本和阅读趋势 | 补置顶评论、发布检查、数据导出和轻量文章反馈 |
| Medium | 阅读列表、文本高亮、回应式互动 | 已有账号收藏和嵌套评论 | 保留账号收藏；补设备端阅读进度与最近阅读，不引入公开高亮以避免隐私和审核负担 |
| Substack | 订阅后的持续回访、推荐发现、讨论社区 | 已有邮件订阅、RSS、评论与账号 | 补文章末订阅入口和内容发现；暂不复制平台型社交网络 |

## 官方资料

- [WordPress.com：相关文章](https://wordpress.com/support/related-posts/)
- [WordPress.com：邮件订阅](https://wordpress.com/support/newsletter/)
- [WordPress.com：分享按钮](https://wordpress.com/support/sharing/)
- [Ghost：文章发布设置](https://ghost.org/help/post-settings/)
- [Ghost：评论](https://ghost.org/help/commenting/)
- [Ghost：文章分析](https://ghost.org/help/post-analytics/)
- [Medium：文本高亮](https://help.medium.com/hc/en-us/articles/214406358-About-highlights)
- [Substack：推荐](https://support.substack.com/hc/en-us/articles/5036794583828-How-can-I-recommend-other-publications-on-Substack)

## 十轮迭代范围

1. 新增按年月浏览的文章归档与全局导航入口。
2. 增加文章分享、复制链接和打印阅读能力。
3. 增加设备端阅读进度、最近阅读和文章末订阅回访入口。
4. 增加公开作者归档、作者链接和服务端可索引页面。
5. 增加置顶评论，让高质量讨论优先展示，并保留后台审计。
6. 增加发布检查清单、字符提示和搜索/分享预览。
7. 增强后台分析可读性并支持 CSV 导出。
8. 补齐新归档页的 canonical、结构化数据和站点地图发现。
9. 对新增流程进行移动端、键盘、减少动态效果和性能优化。
10. 扩展隔离联调、健康检查和发布后验收，覆盖本轮新增核心路径。

## 明确不做

- 不引入付费订阅、广告、第三方追踪或平台型信息流，避免改变个人知识博客定位。
- 不把账号数据、评论状态或编辑内容迁移到浏览器存储；设备端阅读进度只作为可清除的本地偏好。
- 不为对齐竞品而重写 Vue、Spring Boot、MySQL 或现有发布架构。
