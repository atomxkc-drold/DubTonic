package com.dubtonic.app.playback

import androidx.compose.ui.graphics.Color

/** What kind of thing the phone is currently playing through. */
enum class OutputKind(val label: String) {
    EARBUDS("Earbuds"),
    HEADPHONES("Headphones"),
    SPEAKER("Speaker"),
    CAR("Car / head unit"),
    PHONE("This phone"),
    WIRED("Wired headphones"),
    USB("USB audio"),
    OTHER("Audio device"),
}

/**
 * A recognised brand, drawn as a compact mark in the Now Playing output chip.
 *
 * The mark is a short wordmark/monogram in the brand's own colour rather than imported
 * artwork: the chip is 46 dp round, and no network or bundled raster logos are available
 * offline. Longer names use their recognisable initials (Sennheiser → SEN, Harman Kardon
 * → HK, Audio-Technica → AT). Unmatched devices fall back to the device-type glyph.
 */
data class DeviceBrand(
    val label: String,
    val mark: String,
    val color: Color,
    /** Matched as whole words inside the lower-cased device name. */
    val tokens: List<String> = emptyList(),
    /** Matched as plain substrings, for model-family prefixes such as `wh-` or `ath-`. */
    val prefixes: List<String> = emptyList(),
)

/**
 * Audio and car brands people actually pair with a phone, most specific first. Matching is
 * case-insensitive and only needs one hit, so a device named "JBL Flip 6" or "WH-1000XM5"
 * lands on the right mark before any generic classification runs.
 */
object DeviceBrands {

    private const val WHITE = 0xFFF4F2EC
    private const val ORANGE = 0xFFFF6A00
    private const val RED = 0xFFE4252B
    private const val BLUE = 0xFF2F6BFF
    private const val GOLD = 0xFFF2C14E
    private const val SILVER = 0xFFC3CBD1
    private const val PURPLE = 0xFFA98BFF
    private const val GREEN = 0xFF3DDC84

    val all: List<DeviceBrand> = listOf(
        DeviceBrand("Sony", "SONY", Color(WHITE), tokens = listOf("sony"), prefixes = listOf("wh-", "wf-", "wi-", "mdr-", "linkbuds", "xav-")),
        DeviceBrand("JBL", "JBL", Color(ORANGE), tokens = listOf("jbl"), prefixes = listOf("jbl")),
        DeviceBrand("JLab", "JLAB", Color(GOLD), tokens = listOf("jlab"), prefixes = listOf("jlab", "go air", "go pop", "epic air", "jbuddies")),
        DeviceBrand("Bose", "BOSE", Color(WHITE), tokens = listOf("bose"), prefixes = listOf("quietcomfort", "soundlink", "soundwear")),
        DeviceBrand("Apple", "AirPods", Color(WHITE), tokens = listOf("apple", "airpods")),
        DeviceBrand("Beats", "b", Color(RED), tokens = listOf("beats"), prefixes = listOf("powerbeats", "beats fit", "beats studio", "solo ")),
        DeviceBrand("Samsung", "SAMS", Color(BLUE), tokens = listOf("samsung"), prefixes = listOf("galaxy buds", "galaxy watch", "sm-")),
        DeviceBrand("Sennheiser", "SEN", Color(WHITE), tokens = listOf("sennheiser"), prefixes = listOf("momentum", "ie 2", "ie 6", "ie 9", "hd 4", "hd 5", "hd 6", "hd 8")),
        DeviceBrand("Audio-Technica", "AT", Color(WHITE), tokens = listOf("audio-technica", "audiotechnica"), prefixes = listOf("ath-")),
        DeviceBrand("Jabra", "JAB", Color(GOLD), tokens = listOf("jabra"), prefixes = listOf("elite ", "evolve2")),
        DeviceBrand("Skullcandy", "SK", Color(WHITE), tokens = listOf("skullcandy"), prefixes = listOf("crusher", "hesh", "indy", "sesh", "rail anc")),
        DeviceBrand("Soundcore", "SC", Color(BLUE), tokens = listOf("soundcore"), prefixes = listOf("life q", "life dot", "life p", "liberty", "space a", "motion ", "boom 2", "rave")),
        DeviceBrand("Anker", "ANK", Color(BLUE), tokens = listOf("anker")),
        DeviceBrand("Marshall", "M", Color(GOLD), tokens = listOf("marshall"), prefixes = listOf("emberton", "stanmore", "kilburn", "woburn", "willen", "middleton", "major ", "minor ")),
        DeviceBrand("Harman Kardon", "HK", Color(WHITE), tokens = listOf("harman", "kardon"), prefixes = listOf("harman")),
        DeviceBrand("Bang & Olufsen", "B&O", Color(WHITE), tokens = listOf("bang & olufsen", "bang and olufsen", "b&o"), prefixes = listOf("beoplay", "beosound", "beolit")),
        DeviceBrand("Sonos", "SONOS", Color(WHITE), tokens = listOf("sonos"), prefixes = listOf("era 1", "era 3", "roam", "move 2", "one sl")),
        DeviceBrand("Shure", "SHU", Color(WHITE), tokens = listOf("shure"), prefixes = listOf("se2", "se5", "se8", "aonic")),
        DeviceBrand("Nothing", "N", Color(WHITE), tokens = listOf("nothing"), prefixes = listOf("ear (", "ear (a)", "ear (2)", "cmf ")),
        DeviceBrand("Xiaomi", "mi", Color(ORANGE), tokens = listOf("xiaomi", "redmi"), prefixes = listOf("mi buds", "mi true", "redmi buds")),
        DeviceBrand("Huawei", "HUA", Color(RED), tokens = listOf("huawei"), prefixes = listOf("freebuds", "freelace")),
        DeviceBrand("Google", "G", Color(GREEN), tokens = listOf("google", "pixel buds"), prefixes = listOf("pixel buds")),
        DeviceBrand("OnePlus", "1+", Color(RED), tokens = listOf("oneplus", "one plus"), prefixes = listOf("oneplus buds", "bullets wireless")),
        DeviceBrand("Tribit", "TRI", Color(SILVER), tokens = listOf("tribit"), prefixes = listOf("stormbox")),
        DeviceBrand("boAt", "bA", Color(RED), tokens = listOf("boat"), prefixes = listOf("boAt", "airdopes", "rockerz", "stone ")),
        DeviceBrand("JVC", "JVC", Color(WHITE), tokens = listOf("jvc"), prefixes = listOf("ha-", "kw-")),
        DeviceBrand("Panasonic", "PAN", Color(BLUE), tokens = listOf("panasonic")),
        DeviceBrand("Philips", "PHI", Color(BLUE), tokens = listOf("philips"), prefixes = listOf("tah", "shb", "fidelio")),
        DeviceBrand("LG", "LG", Color(0xFFA50034), tokens = listOf("lg electronics"), prefixes = listOf("lg tone", "lg hbs", "lg-")),
        DeviceBrand("Yamaha", "YAM", Color(PURPLE), tokens = listOf("yamaha")),
        DeviceBrand("Denon", "DEN", Color(WHITE), tokens = listOf("denon")),
        DeviceBrand("Pioneer", "PIO", Color(WHITE), tokens = listOf("pioneer"), prefixes = listOf("deh-", "dmh-", "dj-")),
        DeviceBrand("Kenwood", "KEN", Color(RED), tokens = listOf("kenwood"), prefixes = listOf("ddx-", "dmx-", "kx-")),
        DeviceBrand("Alpine", "ALP", Color(BLUE), tokens = listOf("alpine"), prefixes = listOf("ilx-", "ine-", "cdE-")),
        DeviceBrand("Bowers & Wilkins", "B&W", Color(WHITE), tokens = listOf("bowers", "b&w"), prefixes = listOf("px7", "px8", "pi5", "pi7")),
        DeviceBrand("Technics", "TEC", Color(WHITE), tokens = listOf("technics"), prefixes = listOf("eah-", "az-")),
        DeviceBrand("Edifier", "EDI", Color(WHITE), tokens = listOf("edifier")),
        DeviceBrand("FiiO", "FIIO", Color(WHITE), tokens = listOf("fiio")),
        DeviceBrand("QCY", "QCY", Color(ORANGE), tokens = listOf("qcy")),
        DeviceBrand("TOZO", "TOZ", Color(SILVER), tokens = listOf("tozo")),
        DeviceBrand("EarFun", "EF", Color(SILVER), tokens = listOf("earfun")),
        DeviceBrand("SoundPeats", "SP", Color(SILVER), tokens = listOf("soundpeats")),
        DeviceBrand("Moondrop", "MD", Color(SILVER), tokens = listOf("moondrop")),
        DeviceBrand("Baseus", "BAS", Color(BLUE), tokens = listOf("baseus")),
        DeviceBrand("OPPO", "OP", Color(GREEN), tokens = listOf("oppo"), prefixes = listOf("enco ")),
        DeviceBrand("realme", "RM", Color(GOLD), tokens = listOf("realme")),
        DeviceBrand("vivo", "VIVO", Color(BLUE), tokens = listOf("vivo"), prefixes = listOf("tws ") ),
        DeviceBrand("Motorola", "MOT", Color(BLUE), tokens = listOf("motorola"), prefixes = listOf("moto buds")),
        DeviceBrand("Amazon", "AMZ", Color(0xFF00A8E1), tokens = listOf("amazon", "echo")),
        DeviceBrand("Roku", "ROK", Color(PURPLE), tokens = listOf("roku")),
        // Car head units: the make is the only name the stereo usually advertises.
        DeviceBrand("BMW", "BMW", Color(0xFF1C69D4), tokens = listOf("bmw")),
        DeviceBrand("Mercedes", "MB", Color(SILVER), tokens = listOf("mercedes", "benz")),
        DeviceBrand("Audi", "AUDI", Color(0xFFBB0A30), tokens = listOf("audi")),
        DeviceBrand("Toyota", "TOY", Color(0xFFEB0A1E), tokens = listOf("toyota")),
        DeviceBrand("Honda", "HON", Color(0xFFCC0000), tokens = listOf("honda")),
        DeviceBrand("Hyundai", "HYU", Color(0xFF002C5F), tokens = listOf("hyundai")),
        DeviceBrand("Kia", "KIA", Color(0xFF05141F), tokens = listOf("kia")),
        DeviceBrand("Tesla", "TES", Color(RED), tokens = listOf("tesla")),
        DeviceBrand("Ford", "FORD", Color(0xFF003478), tokens = listOf("ford")),
        DeviceBrand("Chevrolet", "CHEV", Color(GOLD), tokens = listOf("chevrolet")),
        DeviceBrand("Mazda", "MAZ", Color(0xFF910A2D), tokens = listOf("mazda")),
        DeviceBrand("Nissan", "NIS", Color(0xFFC3002F), tokens = listOf("nissan")),
        DeviceBrand("Subaru", "SUB", Color(0xFF013C74), tokens = listOf("subaru")),
        DeviceBrand("Volvo", "VOL", Color(0xFF1F2A44), tokens = listOf("volvo")),
        DeviceBrand("Porsche", "POR", Color(0xFFB12B28), tokens = listOf("porsche")),
        DeviceBrand("Lexus", "LEX", Color(SILVER), tokens = listOf("lexus")),
        DeviceBrand("Jeep", "JEEP", Color(0xFF3A4D2C), tokens = listOf("jeep")),
        DeviceBrand("Dodge", "DOD", Color(0xFFB21F2D), tokens = listOf("dodge")),
        DeviceBrand("Volkswagen", "VW", Color(0xFF001E50), tokens = listOf("volkswagen"), prefixes = listOf("vw ")),
        DeviceBrand("Uconnect", "UC", Color(0xFF00A3E0), tokens = listOf("uconnect")),
        DeviceBrand("Android Auto", "AA", Color(0xFF3DDC84), tokens = listOf("android auto")),
        DeviceBrand("CarPlay", "CP", Color(WHITE), tokens = listOf("carplay", "apple carplay")),
    )

    fun detect(deviceName: String): DeviceBrand? {
        if (deviceName.isBlank()) return null
        val name = deviceName.lowercase()
        return all.firstOrNull { brand ->
            brand.tokens.any { token -> hasWord(name, token) } ||
                brand.prefixes.any { prefix -> name.contains(prefix.lowercase()) }
        }
    }

    /** Whole-word match so "audi" cannot fire inside "audio-technica". */
    private fun hasWord(haystack: String, word: String): Boolean {
        if (word.isBlank()) return false
        var index = haystack.indexOf(word)
        while (index >= 0) {
            val before = haystack.getOrNull(index - 1)
            val after = haystack.getOrNull(index + word.length)
            val beforeOk = before == null || !before.isLetterOrDigit()
            val afterOk = after == null || !after.isLetterOrDigit()
            if (beforeOk && afterOk) return true
            index = haystack.indexOf(word, index + 1)
        }
        return false
    }
}
