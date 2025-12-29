package ireader.novelupdates

import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.http.Parameters
import io.ktor.http.encodeURLParameter
import ireader.core.source.Dependencies
import ireader.core.source.SourceFactory
import ireader.core.source.asJsoup
import ireader.core.source.model.ChapterInfo
import ireader.core.source.model.Command
import ireader.core.source.model.CommandList
import ireader.core.source.model.Filter
import ireader.core.source.model.FilterList
import ireader.core.source.model.MangaInfo
import tachiyomix.annotations.Extension

@Extension
abstract class NovelUpdates(private val deps: Dependencies) : SourceFactory(deps) {

    override val lang: String get() = "en"
    override val baseUrl: String get() = "https://www.novelupdates.com"
    override val id: Long get() = 25
    override val name: String get() = "NovelUpdates"

    override fun getFilters(): FilterList = listOf(Filter.Title())

    override fun getCommands(): CommandList = listOf(
        Command.Detail.Fetch(),
        Command.Content.Fetch(),
        Command.Chapter.Fetch()
    )

    // Helper function to reduce repetition (pattern from RoyalRoad, NovelParadise)
    private fun rankingFetcher(name: String, rankType: String) = BaseExploreFetcher(
        key = name,
        endpoint = "/series-ranking/?rank=$rankType&pg={page}",
        selector = "div.search_main_box_nu",
        nameSelector = ".search_title > a",
        linkSelector = ".search_title > a",
        linkAtt = "href",
        coverSelector = "img",
        coverAtt = "src",
        nextPageSelector = ".digg_pagination a.next_page"
    )

    private fun searchFetcher() = BaseExploreFetcher(
        key = "Search",
        endpoint = "/series-finder/?sf=1&sh={query}&sort=srank&order=asc&pg={page}",
        selector = "div.search_main_box_nu",
        nameSelector = ".search_title > a",
        linkSelector = ".search_title > a",
        linkAtt = "href",
        coverSelector = "img",
        coverAtt = "src",
        nextPageSelector = ".digg_pagination a.next_page",
        type = Type.Search,
        onQuery = { it.replace("'", "'").replace("'", "'").encodeURLParameter() }
    )

    override val exploreFetchers: List<BaseExploreFetcher>
        get() = listOf(
            rankingFetcher("Trending", "week"),
            rankingFetcher("Popular", "popular"),
            rankingFetcher("Monthly", "month"),
            BaseExploreFetcher(
                key = "Latest",
                endpoint = "/novelslisting/?sort=7&order=1&status=1&pg={page}",
                selector = "div.search_main_box_nu",
                nameSelector = ".search_title > a",
                linkSelector = ".search_title > a",
                linkAtt = "href",
                coverSelector = "img",
                coverAtt = "src",
                nextPageSelector = ".digg_pagination a.next_page"
            ),
            searchFetcher()
        )

    override val detailFetcher = Detail(
        nameSelector = ".seriestitlenu",
        coverSelector = ".seriesimg > img",
        coverAtt = "src",
        authorBookSelector = "#showauthors #authtag",
        categorySelector = "#seriesgenre a",
        descriptionSelector = "#editdescription p",
        statusSelector = "#editstatus",
        onStatus = { status ->
            if (status.contains("Complete", ignoreCase = true)) MangaInfo.COMPLETED
            else MangaInfo.ONGOING
        }
    )

    override val chapterFetcher = Chapters(
        selector = "li.sp_li_chp",
        nameSelector = "li",
        linkSelector = "a:nth-child(2)",
        linkAtt = "href",
        onLink = { "https:$it" }
    )

    override val contentFetcher = Content(
        pageTitleSelector = "h1,h2,h3,h4,h5,h6",
        pageContentSelector = "p"
    )

    override suspend fun getChapterList(
        manga: MangaInfo,
        commands: List<Command<*>>
    ): List<ChapterInfo> {
        val html = client.get(requestBuilder(manga.key)).asJsoup()
        val bookId = html.select("#mypostid").attr("value")

        val chapterHtml = client.submitForm(
            url = "https://www.novelupdates.com/wp-admin/admin-ajax.php",
            formParameters = Parameters.build {
                append("action", "nd_getchapters")
                append("mygrr", "0")
                append("mypostid", bookId)
            }
        ) {
            headersBuilder()
        }.asJsoup()

        val chapters = chaptersParse(
            chapterHtml
        )

        return chapters.reversed()
    }
}
