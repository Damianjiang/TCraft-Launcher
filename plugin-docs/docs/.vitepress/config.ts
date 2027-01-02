import { defineConfig } from 'vitepress'
import { defineTeekConfig } from 'vitepress-theme-teek/config'

const teekConfig = defineTeekConfig({
  teekTheme: true,
  teekHome: false,
  vpHome: true,

  viewTransition: {
    enabled: true,
    mode: 'out-in',
    duration: 300,
    easing: 'ease-in'
  },

  codeBlock: {
    enabled: true,
    collapseHeight: 700
  },

  backTop: {
    enabled: true,
    content: 'progress'
  },

  themeEnhance: {
    enabled: true,
    position: 'top',
    layoutSwitch: {
      defaultMode: 'fullWidth'
    }
  },

  toComment: { enabled: false },
  notice: { enabled: false },
  articleBanner: { enabled: false },
  articleUpdate: { enabled: false },
  articleAnalyze: { enabled: false },
  breadcrumb: { enabled: false },

  footerInfo: {
    topMessage: [],
    bottomMessage: [],
    theme: { show: false },
    copyright: { show: false }
  },

  loading: false,

  vitePlugins: {
    sidebar: false,
    permalink: false,
    mdH1: false,
    docAnalysis: false
  }
})

const base = process.env.BASE_PATH || '/TCraft-Launcher/wiki/'

const legalZh = [
  { text: '许可与条款', link: '/license' },
  { text: '用户协议', link: '/legal/terms' },
  { text: '隐私政策', link: '/legal/privacy' }
]
const legalEn = [
  { text: 'License and terms', link: '/en/license' },
  { text: 'Terms', link: '/en/legal/terms' },
  { text: 'Privacy', link: '/en/legal/privacy' }
]
const legalTw = [
  { text: '授權與條款', link: '/zh-tw/license' },
  { text: '使用者條款', link: '/zh-tw/legal/terms' },
  { text: '隱私權政策', link: '/zh-tw/legal/privacy' }
]

const navZh = [
  { text: '首页', link: '/' },
  { text: '安卓版', link: '/android' },
  { text: '快速开始', link: '/guide' },
  { text: 'API', link: '/api' },
  { text: '事件', link: '/events' },
  { text: '能力手册', link: '/capabilities' },
  { text: '示例', link: '/examples' },
  { text: '进阶参考', link: '/references' },
  { text: '法律', items: legalZh },
  { text: '官方网站', link: 'https://damianjiang.github.io/TCraft-Launcher/' },
]

const navEn = [
  { text: 'Home', link: '/en/' },
  { text: 'Android', link: '/en/android' },
  { text: 'Quick start', link: '/en/guide' },
  { text: 'API', link: '/en/api' },
  { text: 'Events', link: '/en/events' },
  { text: 'Capabilities', link: '/en/capabilities' },
  { text: 'Examples', link: '/en/examples' },
  { text: 'Reference', link: '/en/references' },
  { text: 'Legal', items: legalEn },
  { text: 'Website', link: 'https://damianjiang.github.io/TCraft-Launcher/' },
]

const navTw = [
  { text: '首頁', link: '/zh-tw/' },
  { text: 'Android 版', link: '/zh-tw/android' },
  { text: '快速開始', link: '/zh-tw/guide' },
  { text: 'API', link: '/zh-tw/api' },
  { text: '事件', link: '/zh-tw/events' },
  { text: '能力手冊', link: '/zh-tw/capabilities' },
  { text: '範例', link: '/zh-tw/examples' },
  { text: '進階參考', link: '/zh-tw/references' },
  { text: '法律', items: legalTw },
  { text: '官方網站', link: 'https://damianjiang.github.io/TCraft-Launcher/' },
]

const sidebarZh = [
  {
    text: '开始',
    items: [
      { text: '插件系统概览', link: '/overview' },
      { text: '新手入门', link: '/guide' },
      { text: '便携插件', link: '/portable' }
    ]
  },
  {
    text: '安卓版',
    items: [
      { text: '概览、构建与许可', link: '/android' }
    ]
  },
  {
    text: '参考',
    items: [
      { text: 'plugin.json 清单', link: '/manifest' },
      { text: 'API 参考', link: '/api' },
      { text: '事件与插件标准', link: '/events' },
      { text: '网络、系统与桌面能力', link: '/capabilities' },
      { text: '界面与布局扩展', link: '/ui' },
      { text: '命令、弹窗与事件', link: '/commands' }
    ]
  },
  {
    text: '实践',
    items: [
      { text: '完整示例与模板', link: '/examples' },
      { text: '进阶与参考资料', link: '/references' },
      { text: '常见问题', link: '/faq' }
    ]
  },
  {
    text: '法律',
    items: legalZh
  },
  {
    text: '链接',
    items: [
      { text: 'TCraft 官方网站', link: 'https://damianjiang.github.io/TCraft-Launcher/' },
      { text: 'TCWiki 服务器文档', link: 'https://tcwiki.pages.dev' },
      { text: '下载启动器', link: 'https://github.com/Damianjiang/TCraft-Launcher/releases/latest' },
      { text: '源码仓库', link: 'https://github.com/Damianjiang/TCraft-Launcher' }
    ]
  }
]

const sidebarEn = [
  {
    text: 'Start',
    items: [
      { text: 'Plugin system overview', link: '/en/overview' },
      { text: 'Getting started', link: '/en/guide' },
      { text: 'Portable plugins', link: '/en/portable' }
    ]
  },
  {
    text: 'Android',
    items: [
      { text: 'Overview, build and license', link: '/en/android' }
    ]
  },
  {
    text: 'Reference',
    items: [
      { text: 'plugin.json manifest', link: '/en/manifest' },
      { text: 'API reference', link: '/en/api' },
      { text: 'Events and plugin standard', link: '/en/events' },
      { text: 'Network, system and desktop', link: '/en/capabilities' },
      { text: 'UI and layout', link: '/en/ui' },
      { text: 'Commands, dialogs and events', link: '/en/commands' }
    ]
  },
  {
    text: 'Practice',
    items: [
      { text: 'Examples and templates', link: '/en/examples' },
      { text: 'Advanced reference', link: '/en/references' },
      { text: 'FAQ', link: '/en/faq' }
    ]
  },
  {
    text: 'Legal',
    items: legalEn
  },
  {
    text: 'Links',
    items: [
      { text: 'TCraft website', link: 'https://damianjiang.github.io/TCraft-Launcher/' },
      { text: 'TCWiki', link: 'https://tcwiki.pages.dev' },
      { text: 'Download launcher', link: 'https://github.com/Damianjiang/TCraft-Launcher/releases/latest' },
      { text: 'Source repository', link: 'https://github.com/Damianjiang/TCraft-Launcher' }
    ]
  }
]

const sidebarTw = [
  {
    text: '開始',
    items: [
      { text: '外掛系統概覽', link: '/zh-tw/overview' },
      { text: '新手入門', link: '/zh-tw/guide' },
      { text: '可攜外掛', link: '/zh-tw/portable' }
    ]
  },
  {
    text: 'Android 版',
    items: [
      { text: '概覽、建置與授權', link: '/zh-tw/android' }
    ]
  },
  {
    text: '參考',
    items: [
      { text: 'plugin.json 清單', link: '/zh-tw/manifest' },
      { text: 'API 參考', link: '/zh-tw/api' },
      { text: '事件與外掛標準', link: '/zh-tw/events' },
      { text: '網路、系統與桌面能力', link: '/zh-tw/capabilities' },
      { text: '介面與版面配置', link: '/zh-tw/ui' },
      { text: '指令、對話框與事件', link: '/zh-tw/commands' }
    ]
  },
  {
    text: '實作',
    items: [
      { text: '完整範例與範本', link: '/zh-tw/examples' },
      { text: '進階與參考資料', link: '/zh-tw/references' },
      { text: '常見問題', link: '/zh-tw/faq' }
    ]
  },
  {
    text: '法律',
    items: legalTw
  },
  {
    text: '連結',
    items: [
      { text: 'TCraft 官方網站', link: 'https://damianjiang.github.io/TCraft-Launcher/' },
      { text: 'TCWiki 伺服器文件', link: 'https://tcwiki.pages.dev' },
      { text: '下載啟動器', link: 'https://github.com/Damianjiang/TCraft-Launcher/releases/latest' },
      { text: '原始碼儲存庫', link: 'https://github.com/Damianjiang/TCraft-Launcher' }
    ]
  }
]

const searchZh = {
  provider: 'local',
  options: {
    translations: {
      button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
      modal: {
        displayDetails: '显示详情',
        resetButtonTitle: '清除查询条件',
        backButtonTitle: '返回',
        noResultsText: '未找到相关内容',
        footer: {
          selectText: '选择',
          navigateText: '切换',
          closeText: '关闭'
        }
      }
    }
  }
}

const searchEn = {
  provider: 'local',
  options: {
    translations: {
      button: { buttonText: 'Search docs', buttonAriaLabel: 'Search docs' },
      modal: {
        displayDetails: 'Display details',
        resetButtonTitle: 'Clear query',
        backButtonTitle: 'Back',
        noResultsText: 'No results found',
        footer: {
          selectText: 'to select',
          navigateText: 'to navigate',
          closeText: 'to close'
        }
      }
    }
  }
}

const searchTw = {
  provider: 'local',
  options: {
    translations: {
      button: { buttonText: '搜尋文件', buttonAriaLabel: '搜尋文件' },
      modal: {
        displayDetails: '顯示詳情',
        resetButtonTitle: '清除查詢條件',
        backButtonTitle: '返回',
        noResultsText: '找不到相關內容',
        footer: {
          selectText: '選擇',
          navigateText: '切換',
          closeText: '關閉'
        }
      }
    }
  }
}

const localeTheme = (siteTitle, nav, sidebar, search, outlineLabel, prev, next, message, copyright, labels) => ({
  siteTitle,
  logo: '/logo.png',
  nav,
  sidebar,
  search,
  outline: { level: [2, 3], label: outlineLabel },
  docFooter: { prev, next },
  footer: { message, copyright },
  returnToTopLabel: labels.returnTop,
  darkModeSwitchLabel: labels.theme,
  sidebarMenuLabel: labels.menu,
  darkModeSwitchTitle: labels.darkTitle,
  lightModeSwitchTitle: labels.lightTitle
})

export default defineConfig({
  extends: teekConfig,
  lang: 'zh-CN',
  title: 'TCraft Launcher 开发文档站',
  description: 'TCraft Launcher 开发文档站：启动器使用说明、插件开发入门、清单与 API 参考、示例与政策条款。',
  base,
  // Build output goes straight into the site dir; served from /wiki/ after deploy.
  outDir: '../../website/wiki',

  head: [
    ['link', { rel: 'icon', href: base + 'logo.png' }],
    ['meta', { property: 'og:type', content: 'website' }],
    ['link', { rel: 'preconnect', href: 'https://damianjiang.github.io' }],
    ['link', { rel: 'dns-prefetch', href: 'https://damianjiang.github.io' }]
  ],

  lastUpdated: true,
  cleanUrls: true,
  appearance: 'dark',
  ignoreDeadLinks: true,

  vite: {
    build: {
      chunkSizeWarningLimit: 1000,
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (id.includes('vitepress-theme-teek')) return 'teek'
            if (id.includes('node_modules/vue') || id.includes('node_modules/@vue')) return 'vue-vendor'
            if (id.includes('node_modules/medium-zoom') || id.includes('node_modules/nprogress')) return 'utils'
          }
        }
      }
    }
  },

  locales: {
    root: {
      label: '简体中文',
      lang: 'zh-CN',
      title: 'TCraft Launcher 开发文档站',
      description: 'TCraft Launcher 开发文档站：启动器使用说明、插件开发入门、清单与 API 参考、示例与政策条款。',
      head: [
        ['meta', { property: 'og:title', content: 'TCraft Launcher 开发文档站' }],
        ['meta', { property: 'og:description', content: 'TCraft Launcher 的文档站：启动器功能、插件开发、API 参考、示例与政策条款。' }]
      ],
      themeConfig: localeTheme(
        'TCL 开发文档站',
        navZh,
        sidebarZh,
        searchZh,
        '本页目录',
        '上一篇',
        '下一篇',
        'TCraft Launcher 开发文档站 · TCraft 插件通用标准 tps-2027.1',
        '© 2026 TCraftLauncher 开发组',
        {
          returnTop: '返回顶部',
          theme: '主题',
          menu: '菜单',
          darkTitle: '切换深色模式',
          lightTitle: '切换浅色模式'
        }
      )
    },
    en: {
      label: 'English',
      lang: 'en-US',
      title: 'TCraft Launcher Documentation',
      description: 'TCraft Launcher documentation: launcher guides, plugin development, manifest and API reference, examples and policies.',
      head: [
        ['meta', { property: 'og:title', content: 'TCraft Launcher Documentation' }],
        ['meta', { property: 'og:description', content: 'Documentation site for TCraft Launcher: features, plugin development, API reference, examples and policies.' }]
      ],
      themeConfig: localeTheme(
        'TCL Docs',
        navEn,
        sidebarEn,
        searchEn,
        'On this page',
        'Previous',
        'Next',
        'TCraft Launcher documentation · TCraft Plugin Standard tps-2027.1',
        '© 2026 TCraftLauncher Development Group',
        {
          returnTop: 'Return to top',
          theme: 'Theme',
          menu: 'Menu',
          darkTitle: 'Switch to dark mode',
          lightTitle: 'Switch to light mode'
        }
      )
    },
    'zh-tw': {
      label: '繁體中文',
      lang: 'zh-TW',
      title: 'TCraft Launcher 開發文件站',
      description: 'TCraft Launcher 開發文件站：啟動器使用說明、外掛開發入門、清單與 API 參考、範例與政策條款。',
      head: [
        ['meta', { property: 'og:title', content: 'TCraft Launcher 開發文件站' }],
        ['meta', { property: 'og:description', content: 'TCraft Launcher 的文件站：啟動器功能、外掛開發、API 參考、範例與政策條款。' }]
      ],
      themeConfig: localeTheme(
        'TCL 開發文件站',
        navTw,
        sidebarTw,
        searchTw,
        '本頁目錄',
        '上一篇',
        '下一篇',
        'TCraft Launcher 開發文件站 · TCraft 外掛通用標準 tps-2027.1',
        '© 2026 TCraftLauncher 開發組',
        {
          returnTop: '返回頂部',
          theme: '主題',
          menu: '選單',
          darkTitle: '切換深色模式',
          lightTitle: '切換淺色模式'
        }
      )
    }
  }
})
