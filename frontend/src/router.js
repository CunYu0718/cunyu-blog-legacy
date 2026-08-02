import { createRouter, createWebHistory } from 'vue-router'
import HomeView from './views/HomeView.vue'
import { setPageSeo } from './utils/seo'
import { fetchMe } from './api/auth'
import { canWrite, clearSession, isAdmin, isAuthenticated, isStaff, refreshUser } from './stores/auth'

const PostDetailView = () => import('./views/PostDetailView.vue')
const ArchiveView = () => import('./views/ArchiveView.vue')
const ArchiveIndexView = () => import('./views/ArchiveIndexView.vue')
const PeriodArchiveView = () => import('./views/PeriodArchiveView.vue')
const EditorView = () => import('./views/EditorView.vue')
const AboutView = () => import('./views/AboutView.vue')
const LoginView = () => import('./views/LoginView.vue')
const RegisterView = () => import('./views/RegisterView.vue')
const ForgotPasswordView = () => import('./views/ForgotPasswordView.vue')
const ResetPasswordView = () => import('./views/ResetPasswordView.vue')
const VerifyEmailView = () => import('./views/VerifyEmailView.vue')
const SubscriptionView = () => import('./views/SubscriptionView.vue')
const AccountView = () => import('./views/AccountView.vue')
const PrivacyView = () => import('./views/PrivacyView.vue')
const AdminLayout = () => import('./views/AdminLayout.vue')
const AdminDashboardView = () => import('./views/AdminDashboardView.vue')
const UserManagementView = () => import('./views/UserManagementView.vue')
const PostManagementView = () => import('./views/PostManagementView.vue')
const TaxonomyManagementView = () => import('./views/TaxonomyManagementView.vue')
const CommentManagementView = () => import('./views/CommentManagementView.vue')
const ProfileSettingsView = () => import('./views/ProfileSettingsView.vue')
const AuditLogView = () => import('./views/AuditLogView.vue')
const NotFoundView = () => import('./views/NotFoundView.vue')

const routes = [
  { path: '/', name: 'home', component: HomeView, meta: { title: '村雨博客', image: '/og.jpg' } },
  { path: '/about', name: 'about', component: AboutView, meta: { title: '关于', description: '了解村雨博客的内容方向与技术栈。' } },
  { path: '/login', name: 'login', component: LoginView, meta: { title: '账号登录', noindex: true } },
  { path: '/register', name: 'register', component: RegisterView, meta: { title: '注册账号', noindex: true } },
  { path: '/forgot-password', name: 'forgot-password', component: ForgotPasswordView, meta: { title: '找回密码', noindex: true } },
  { path: '/reset-password', name: 'reset-password', component: ResetPasswordView, meta: { title: '设置新密码', noindex: true } },
  { path: '/verify-email', name: 'verify-email', component: VerifyEmailView, meta: { title: '验证邮箱', noindex: true } },
  { path: '/subscription', name: 'subscription', component: SubscriptionView, meta: { title: '邮件订阅', noindex: true } },
  { path: '/account', name: 'account', component: AccountView, meta: { title: '个人中心', requiresAuth: true, noindex: true } },
  { path: '/privacy', name: 'privacy', component: PrivacyView, meta: { title: '隐私说明', description: '村雨博客账号与互动数据隐私说明。' } },
  { path: '/archives', name: 'archives', component: ArchiveIndexView, meta: { title: '文章归档', description: '按年月浏览村雨博客的全部文章。' } },
  { path: '/archives/:year/:month', name: 'period-archive', component: PeriodArchiveView, props: true, meta: { title: '月份归档' } },
  { path: '/authors/:name', name: 'author-archive', component: ArchiveView, props: { kind: 'author' }, meta: { title: '作者归档' } },
  { path: '/categories/:name', name: 'category-archive', component: ArchiveView, props: { kind: 'category' }, meta: { title: '分类归档' } },
  { path: '/tags/:name', name: 'tag-archive', component: ArchiveView, props: { kind: 'tag' }, meta: { title: '标签归档' } },
  {
    path: '/admin',
    component: AdminLayout,
    meta: { requiresStaff: true },
    children: [
      { path: '', name: 'admin', component: AdminDashboardView, meta: { title: '管理后台' } },
      { path: 'posts', name: 'admin-posts', component: PostManagementView, meta: { title: '文章管理', requiresWrite: true } },
      { path: 'posts/new', name: 'admin-post-new', component: EditorView, meta: { title: '新建文章', requiresWrite: true } },
      { path: 'posts/:id/edit', name: 'admin-post-edit', component: EditorView, props: true, meta: { title: '编辑文章', requiresWrite: true } },
      { path: 'taxonomy', name: 'admin-taxonomy', component: TaxonomyManagementView, meta: { title: '分类标签', requiresWrite: true } },
      { path: 'comments', name: 'admin-comments', component: CommentManagementView, meta: { title: '评论审核', requiresWrite: true } },
      { path: 'users', name: 'admin-users', component: UserManagementView, meta: { title: '用户管理', requiresAdmin: true } },
      { path: 'security', name: 'admin-security', component: ProfileSettingsView, meta: { title: '账号安全' } },
      { path: 'audit', name: 'admin-audit', component: AuditLogView, meta: { title: '操作审计', requiresAdmin: true } }
    ]
  },
  { path: '/posts/new', redirect: '/admin/posts/new' },
  { path: '/posts/:id', name: 'post-detail', component: PostDetailView, props: true },
  { path: '/posts/:id/edit', redirect: (to) => `/admin/posts/${to.params.id}/edit` },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundView, meta: { title: '页面不存在', noindex: true } }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    if (to.hash) return { el: to.hash, behavior: 'smooth' }
    return { top: 0 }
  }
})

let sessionChecked = false

router.beforeEach(async (to) => {
  if (!sessionChecked) {
    try {
      refreshUser(await fetchMe())
    } catch {
      clearSession()
    } finally {
      sessionChecked = true
    }
  }
  if (to.meta.requiresAdmin && !isAdmin.value) {
    return { name: isAuthenticated.value ? 'admin' : 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresStaff && !isStaff.value) {
    return { name: isAuthenticated.value ? 'account' : 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresWrite && !canWrite.value) {
    return { name: isAuthenticated.value ? 'admin' : 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAuth && !isAuthenticated.value) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (['login', 'register'].includes(to.name) && isAuthenticated.value) {
    return { name: isStaff.value ? 'admin' : 'account' }
  }
  return true
})

router.afterEach((to, from) => {
  if (to.name !== 'post-detail') {
    const filteredHome = to.name === 'home' && Object.keys(to.query).length > 0
    setPageSeo({
      title: to.meta.title || '村雨博客',
      description: to.meta.description,
      image: to.meta.image,
      path: filteredHome ? '/' : to.fullPath,
      noindex: Boolean(to.meta.noindex || to.path.startsWith('/admin') || filteredHome)
    })
  }
  if (to.path !== from.path) {
    window.requestAnimationFrame(() => document.getElementById('main-content')?.focus({ preventScroll: true }))
  }
})

export default router
