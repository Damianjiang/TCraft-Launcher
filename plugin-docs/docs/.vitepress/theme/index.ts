import Teek, { TeekConfigProvider, TkLayout, en, zhCn } from 'vitepress-theme-teek'
import 'vitepress-theme-teek/index.css'
import './custom.css'
import { defineComponent, h } from 'vue'
import { useData } from 'vitepress'

// The theme ships zh-CN and en packs only; override the labels it renders on zh-TW pages.
const tw = {
  ...zhCn,
  lang: 'zh-TW',
  tk: {
    ...zhCn.tk,
    articleAnalyze: { ...zhCn.tk.articleAnalyze, label: '文章分析' },
    articleInfo: {
      ...zhCn.tk.articleInfo,
      label: '文章資訊',
      author: '作者',
      createTime: '建立時間',
      updateTime: '更新時間',
      category: '分類',
      tag: '標籤'
    },
    footerInfo: {
      ...zhCn.tk.footerInfo,
      label: '頁尾資訊',
      socialLabel: '社群媒體',
      infoLabel: '頁尾內容'
    },
    rightBottomButton: {
      ...zhCn.tk.rightBottomButton,
      backTopTitle: '返回頂部',
      toComment: '前往留言'
    }
  }
}

// Pass the locale pack down so theme chrome follows the page language, not zh-CN by default.
const LocaleLayout = TeekConfigProvider(
  defineComponent({
    name: 'TclLayout',
    setup() {
      const { localeIndex } = useData()
      return () => {
        const pack = localeIndex.value === 'en' ? en : localeIndex.value === 'zh-tw' ? tw : zhCn
        return h(TkLayout, { locale: pack })
      }
    }
  })
)

export default {
  extends: Teek,
  Layout: LocaleLayout
}
