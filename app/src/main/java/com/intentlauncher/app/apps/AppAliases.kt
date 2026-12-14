package com.intentlauncher.app.apps

/**
 * Human aliases for popular applications, plus a few package-name hints.
 *
 * Everything is normalized (lowercase, no punctuation) and matched against
 * installed app labels / package names. This keeps the launcher useful when the
 * store label differs from what people say (for example "Maps" vs "Google Maps").
 */
object AppAliases {

    private val ALIASES: Map<String, List<String>> = mapOf(
        "whatsapp" to listOf("whatsapp", "com.whatsapp"),
        "whatsapp business" to listOf("whatsapp business", "com.whatsapp.w4b"),
        "youtube" to listOf("youtube", "com.google.android.youtube"),
        "yt" to listOf("youtube", "com.google.android.youtube"),
        "youtube music" to listOf("youtube music", "com.google.android.apps.youtube.music"),
        "yt music" to listOf("youtube music", "com.google.android.apps.youtube.music"),
        "chrome" to listOf("chrome", "google chrome", "com.android.chrome"),
        "google chrome" to listOf("google chrome", "chrome", "com.android.chrome"),
        "browser" to listOf("chrome", "browser"),
        "google" to listOf("google", "chrome", "com.android.chrome"),
        "camera" to listOf("camera", "com.nothing.camera", "com.google.android.googlecamera", "com.oplus.camera"),
        "photos" to listOf("photos", "google photos", "gallery", "com.google.android.apps.photos"),
        "google photos" to listOf("google photos", "photos", "com.google.android.apps.photos"),
        "gallery" to listOf("gallery", "photos", "google photos"),
        "maps" to listOf("maps", "google maps", "com.google.android.apps.maps"),
        "google maps" to listOf("google maps", "maps"),
        "gmail" to listOf("gmail", "com.google.android.gm"),
        "email" to listOf("gmail", "email"),
        "play store" to listOf("play store", "google play", "play", "com.android.vending"),
        "google play" to listOf("google play", "play store", "play", "com.android.vending"),
        "instagram" to listOf("instagram", "com.instagram.android"),
        "ig" to listOf("instagram", "com.instagram.android"),
        "facebook" to listOf("facebook", "com.facebook.katana"),
        "telegram" to listOf("telegram", "org.telegram.messenger"),
        "snapchat" to listOf("snapchat", "com.snapchat.android"),
        "snap" to listOf("snapchat", "com.snapchat.android"),
        "spotify" to listOf("spotify", "com.spotify.music"),
        "netflix" to listOf("netflix", "com.netflix.mediaclient"),
        "prime video" to listOf("prime video", "amazon prime video"),
        "hotstar" to listOf("hotstar", "disney hotstar"),
        "twitter" to listOf("twitter", "x", "com.twitter.android"),
        "x" to listOf("x", "twitter", "com.twitter.android"),
        "reddit" to listOf("reddit", "com.reddit.frontpage"),
        "linkedin" to listOf("linkedin", "com.linkedin.android"),
        "pinterest" to listOf("pinterest", "com.pinterest"),
        "amazon" to listOf("amazon", "com.amazon.mobile.shopping"),
        "flipkart" to listOf("flipkart", "com.flipkart.android"),
        "myntra" to listOf("myntra", "com.myntra.android"),
        "swiggy" to listOf("swiggy", "in.swiggy.android"),
        "zomato" to listOf("zomato", "com.application.zomato"),
        "blinkit" to listOf("blinkit", "com.grofers.customerapp"),
        "zepto" to listOf("zepto", "com.zeptoconsumer"),
        "uber" to listOf("uber", "com.ubercab"),
        "ola" to listOf("ola", "com.olacabs.customer"),
        "rapido" to listOf("rapido", "com.rapido.passenger"),
        "paytm" to listOf("paytm", "net.one97.paytm"),
        "google pay" to listOf("google pay", "gpay", "com.google.android.apps.nbu.paisa.user"),
        "gpay" to listOf("google pay", "gpay", "com.google.android.apps.nbu.paisa.user"),
        "phonepe" to listOf("phonepe", "com.phonepe.app"),
        "phone" to listOf("phone", "dialer", "com.google.android.dialer"),
        "dialer" to listOf("dialer", "phone", "com.google.android.dialer"),
        "messages" to listOf("messages", "messaging", "com.google.android.apps.messaging"),
        "sms" to listOf("messages", "messaging"),
        "contacts" to listOf("contacts", "google contacts", "com.google.android.contacts"),
        "clock" to listOf("clock", "desk clock", "com.google.android.deskclock"),
        "alarm" to listOf("clock", "desk clock", "com.google.android.deskclock"),
        "calculator" to listOf("calculator", "com.google.android.calculator"),
        "calendar" to listOf("calendar", "com.google.android.calendar"),
        "google calendar" to listOf("google calendar", "calendar", "com.google.android.calendar"),
        "settings" to listOf("settings", "com.android.settings"),
        "files" to listOf("files", "file manager", "file explorer"),
        "file manager" to listOf("file manager", "files"),
        "recorder" to listOf("recorder", "sound recorder", "com.nothing.soundrecorder"),
        "sound recorder" to listOf("sound recorder", "recorder"),
        "notes" to listOf("notes", "keep", "google keep"),
        "keep" to listOf("keep", "google keep"),
        "drive" to listOf("drive", "google drive", "com.google.android.apps.docs"),
        "google drive" to listOf("google drive", "drive"),
        "docs" to listOf("docs", "google docs"),
        "meet" to listOf("meet", "google meet"),
        "zoom" to listOf("zoom"),
        "slack" to listOf("slack", "com.slack"),
        "discord" to listOf("discord", "com.discord"),
        "notion" to listOf("notion", "notion id"),
        "chatgpt" to listOf("chatgpt", "openai"),
        "gemini" to listOf("gemini", "google gemini", "com.google.android.apps.bard"),
        "bard" to listOf("gemini", "bard"),
        "canva" to listOf("canva", "com.canva.editor"),
        "truecaller" to listOf("truecaller", "com.truecaller"),
        "jio" to listOf("myjio", "jio"),
        "myjio" to listOf("myjio", "jio"),
    )

    /**
     * Additional normalized search terms for a query, or an empty list when the
     * query is not a known alias.
     */
    fun termsFor(normalizedQuery: String): List<String> =
        ALIASES[normalizedQuery].orEmpty()

    fun knownAliases(): Set<String> = ALIASES.keys
}
