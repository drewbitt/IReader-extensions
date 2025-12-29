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
abstract class NovelUpdates(private val deps: Dependencies) : SourceFactory(
    deps = deps,
) {

    override val lang: String
        get() = "en"
    override val baseUrl: String
        get() = "https://www.novelupdates.com"
    override val id: Long
        get() = 25
    override val name: String
        get() = "NovelUpdates"

    override fun getFilters(): FilterList = listOf(
        Filter.Title(),
    )

    override fun getCommands(): CommandList {
        return listOf(
            Command.Detail.Fetch(),
            Command.Content.Fetch(),
            Command.Chapter.Fetch()
        )
    }

    override val exploreFetchers: List<BaseExploreFetcher>
        get() = listOf(
            // Weekly Ranking - Most popular this week
            BaseExploreFetcher(
                "Trending",
                endpoint = "/series-ranking/?rank=week&pg={page}",
                selector = "div.search_main_box_nu",
                nameSelector = ".search_title > a",
                linkSelector = ".search_title > a",
                linkAtt = "href",
                coverSelector = "img",
                coverAtt = "src",
                nextPageSelector = ".digg_pagination a.next_page",
            ),
            // Latest Updated novels
            BaseExploreFetcher(
                "Latest",
                endpoint = "/novelslisting/?sort=7&order=1&status=1&pg={page}",
                selector = "div.search_main_box_nu",
                nameSelector = ".search_title > a",
                linkSelector = ".search_title > a",
                linkAtt = "href",
                coverSelector = "img",
                coverAtt = "src",
                nextPageSelector = ".digg_pagination a.next_page",
            ),
            // All-time Popular
            BaseExploreFetcher(
                "Popular",
                endpoint = "/series-ranking/?rank=popular&pg={page}",
                selector = "div.search_main_box_nu",
                nameSelector = ".search_title > a",
                linkSelector = ".search_title > a",
                linkAtt = "href",
                coverSelector = "img",
                coverAtt = "src",
                nextPageSelector = ".digg_pagination a.next_page",
            ),
            // Monthly Ranking
            BaseExploreFetcher(
                "Monthly",
                endpoint = "/series-ranking/?rank=month&pg={page}",
                selector = "div.search_main_box_nu",
                nameSelector = ".search_title > a",
                linkSelector = ".search_title > a",
                linkAtt = "href",
                coverSelector = "img",
                coverAtt = "src",
                nextPageSelector = ".digg_pagination a.next_page",
            ),
            // Search using Series Finder - the proper search endpoint
            BaseExploreFetcher(
                "Search",
                endpoint = "/series-finder/?sf=1&sh={query}&sort=srel&order=desc&pg={page}",
                selector = "div.search_main_box_nu",
                nameSelector = ".search_title > a",
                linkSelector = ".search_title > a",
                linkAtt = "href",
                coverSelector = "img",
                coverAtt = "src",
                nextPageSelector = ".digg_pagination a.next_page",
                type = SourceFactory.Type.Search,
                onQuery = { query -> query.encodeURLParameter() }
            ),
        )

    override val detailFetcher: Detail
        get() = SourceFactory.Detail(
            nameSelector = ".seriestitlenu",
            coverSelector = ".seriesimg > img",
            coverAtt = "src",
            authorBookSelector = "#showauthors #authtag",
            categorySelector = "#seriesgenre a",
            descriptionSelector = "#editdescription p",
            statusSelector = "#editstatus",
            onStatus = { status ->
                if (status.contains("Complete")) {
                    MangaInfo.COMPLETED
                } else {
                    MangaInfo.ONGOING
                }
            }
        )

    override val chapterFetcher: Chapters
        get() = SourceFactory.Chapters(
            selector = "li.sp_li_chp",
            nameSelector = "li",
            linkSelector = "a:nth-child(2)",
            linkAtt = "href",
            onLink = {
                "https:$it"
            }
        )

    override val contentFetcher: Content
        get() = SourceFactory.Content(
            pageTitleSelector = "h1,h2,h3,h4,h5,h6",
            pageContentSelector = "p",
        )

    override fun getUserAgent(): String {
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }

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
