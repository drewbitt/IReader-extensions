listOf("en").map { lang ->
  Extension(
    name = "NovelUpdates",
    versionCode = 5,
    libVersion = "2",
    lang = lang,
    description = "Novel Updates - Search novels using Series Finder, browse rankings and latest updates",
    nsfw = false,
    icon = DEFAULT_ICON,
  )
}.also(::register)
