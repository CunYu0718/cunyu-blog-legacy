<template>
  <section class="about-page">
    <div class="page-heading">
      <p>About</p>
      <h1>村雨博客</h1>
    </div>

    <div class="about-layout">
      <article class="about-copy">
        <h2>把经验写成下一次可以复用的地图。</h2>
        <p>
          这里记录前端、后端、部署、调试和长期学习中的关键节点。文章不追求一次写成定论，
          更像持续更新的工作台：问题、尝试、结论和下一步。
        </p>
        <p>
          当前项目使用 Vue 3、Spring Boot 与 MySQL 构建，由 Nginx 提供静态资源、HTTPS 与接口反向代理。
          内容支持 Markdown、修订历史、定时发布、评论审核与 RSS 订阅。
        </p>
      </article>

      <aside class="about-stack">
        <h3>技术栈</h3>
        <span>Vue 3</span>
        <span>Vite</span>
        <span>Spring Boot</span>
        <span>Spring Data JPA</span>
        <span>MySQL + Flyway</span>
        <span>Nginx</span>
        <a href="/rss.xml" target="_blank" rel="alternate noopener noreferrer">RSS 订阅</a>
      </aside>
    </div>
  </section>
</template>
