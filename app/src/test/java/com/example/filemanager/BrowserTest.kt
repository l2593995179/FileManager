package com.example.filemanager

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.filemanager.browser.AdBlocker
import com.example.filemanager.data.BrowserRepository
import com.example.filemanager.ui.BrowserState
import com.example.filemanager.viewmodel.FileViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun adBlockerBlocksAdsAndAllowsNormalSites() {
        assertTrue(AdBlocker.shouldBlock("https://ad.doubleclick.net/ddm/adi/N123"))
        assertTrue(AdBlocker.shouldBlock("https://ads.tencent.com/abc.js"))
        assertTrue(AdBlocker.shouldBlock("https://example.com/ads/banner.png"))
        assertFalse(AdBlocker.shouldBlock("https://www.baidu.com/s?wd=hello"))
        assertFalse(AdBlocker.shouldBlock("https://www.bilibili.com/video/BV1xx"))
        assertFalse(AdBlocker.shouldBlock("data:image/png;base64,AAAA"))
        assertFalse(AdBlocker.shouldBlock("https://example.com/read/article.html"))
    }

    @Test
    fun bookmarksCrud() {
        val repo = BrowserRepository(context)
        repo.bookmarks().forEach { repo.removeBookmark(it.url) }
        assertFalse(repo.isBookmarked("https://a.com"))
        repo.addBookmark("A站", "https://a.com")
        repo.addBookmark("B站", "https://b.com")
        assertTrue(repo.isBookmarked("https://a.com"))
        assertEquals(2, repo.bookmarks().size)
        // 重复添加同 URL 不产生重复项，并排到最前
        repo.addBookmark("A站新标题", "https://a.com")
        assertEquals(2, repo.bookmarks().size)
        assertEquals("A站新标题", repo.bookmarks().first().title)
        repo.removeBookmark("https://a.com")
        assertFalse(repo.isBookmarked("https://a.com"))
        repo.removeBookmark("https://b.com")
    }

    @Test
    fun historyDedupeAndClear() {
        val repo = BrowserRepository(context)
        repo.clearHistory()
        repo.addHistory("百度", "https://www.baidu.com")
        repo.addHistory("B站", "https://www.bilibili.com")
        repo.addHistory("百度", "https://www.baidu.com")
        val h = repo.history()
        assertEquals(2, h.size)
        assertEquals("https://www.baidu.com", h.first().url)
        repo.clearHistory()
        assertTrue(repo.history().isEmpty())
    }

    @Test
    fun scriptsCrud() {
        val repo = BrowserRepository(context)
        repo.scripts().indices.reversed().forEach { repo.removeScript(it) }
        repo.addScript("去广告", "document.body.style.background='#000'")
        repo.addScript("测试", "console.log(1)")
        assertEquals(2, repo.scripts().size)
        assertEquals("去广告", repo.scripts()[0].name)
        repo.removeScript(0)
        assertEquals(1, repo.scripts().size)
        assertEquals("测试", repo.scripts()[0].name)
        repo.removeScript(0)
    }

    @Test
    fun settingsPersist() {
        val repo = BrowserRepository(context)
        repo.adBlock = false
        repo.nightMode = true
        repo.searchEngine = "bing"
        repo.textZoom = 130
        val repo2 = BrowserRepository(context)
        assertFalse(repo2.adBlock)
        assertTrue(repo2.nightMode)
        assertEquals("bing", repo2.searchEngine)
        assertEquals(130, repo2.textZoom)
        // 还原
        repo2.adBlock = true
        repo2.nightMode = false
        repo2.searchEngine = "baidu"
        repo2.textZoom = 100
    }

    @Test
    fun addressNormalizationAndSearchEngines() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = FileViewModel(app)
        val state = BrowserState(context, vm)
        assertEquals("https://www.baidu.com", state.normalize("www.baidu.com"))
        assertEquals("https://example.com/a", state.normalize("https://example.com/a"))
        assertTrue(state.normalize("今天天气怎么样").startsWith("https://www.baidu.com/s?wd="))
        state.updateEngine("bing")
        assertTrue(state.normalize("你好 世界").startsWith("https://cn.bing.com/search?q="))
        state.updateEngine("baidu")
        assertTrue(state.normalize("hello world").contains("hello+world") || state.normalize("hello world").contains("hello%20world"))
    }
}
