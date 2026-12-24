package com.dz.market.domain.quality

import com.dz.market.domain.model.PhysicalCategory
import com.dz.market.domain.model.PhysicalCategory.*
import org.jsoup.Jsoup
import java.text.Normalizer
import kotlin.math.abs

object TextNorm {
    private val marks = Regex("""\p{M}+""")
    private val other = Regex("""[^\p{L}\p{N}]+""")

    /** أحرف صغيرة، بلا تشكيل ولا لكنات، وتوحيد الألف والياء والتاء المربوطة. */
    fun normalize(s: String): String {
        val base = Normalizer.normalize(s, Normalizer.Form.NFKD).replace(marks, "").lowercase()
        val sb = StringBuilder(base.length)
        for (c in base) when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
            'ى' -> sb.append('ي')
            'ة' -> sb.append('ه')
            'ـ' -> {}
            'œ' -> sb.append("oe")
            else -> sb.append(c)
        }
        return sb.toString().replace(other, " ").trim()
    }
}

/** تصنيف محلي بالكلمات (عربية، فرنسية، دارجة لاتينية). العنوان غير الواضح يبقى "غير معروف" ولا يُخمَّن. */
object GoodsClassifier {
    const val UNKNOWN = "unknown"

    private val words: Map<PhysicalCategory, List<String>> = mapOf(
        SMARTPHONES to "iphone,galaxy,redmi,xiaomi,oppo,realme,infinix,tecno,poco,smartphone,telephone,portable android,pixel,honor,هاتف,تيليفون,تلفون,نقال,ايفون,tilifoun,telefon",
        COMPUTER_HARDWARE to "pc,laptop,ordinateur,ssd,nvme,ddr4,ddr5,ram,gtx,rtx,ryzen,intel,carte mere,carte graphique,ecran pc,clavier,souris,lenovo,thinkpad,macbook,imprimante,حاسوب,كمبيوتر,لابتوب,ميكرو,b650m,b760m",
        ELECTRONICS to "tv,televiseur,television,camera,ecouteurs,airpods,casque audio,enceinte,box android,chargeur,power bank,arduino,capteur,تلفاز,تلفزيون,كاميرا,سماعات,شاحن",
        GAMING_ACCESSORIES to "ps5,ps4,playstation,xbox,nintendo,manette,gaming,mousepad,بلايستيشن,العاب فيديو",
        HOME_APPLIANCES to "refrigerateur,frigidaire,machine a laver,lave linge,climatiseur,cuisiniere,micro onde,aspirateur,chauffe eau,chauffage,ثلاجه,غساله,مكيف,طباخه,سخان,سخانات,مكنسه,tellaja,ghessala",
        FURNITURE to "meuble,canape,salon,table,chaise,armoire,lit,matelas,bureau,commode,اثاث,اريكه,طاوله,كرسي,خزانه,سرير,صالون",
        CLOTHING to "robe,veste,pantalon,chemise,chaussure,basket,sac,jean,karakou,caftan,kaftan,djellaba,manteau,hijab,فستان,قميص,سروال,حذاء,جلابه,كركو,ملابس,حجاب",
        AUTOMOTIVE_ACCESSORIES to "autoradio,housse voiture,tapis voiture,camera de recul,jantes,pneu,اكسسوارات سيارات",
        SPARE_PARTS to "piece,pieces,pare choc,phare,moteur occasion,boite vitesse,amortisseur,plaquettes,alternateur,قطع غيار,محرك",
        TOOLS to "perceuse,visseuse,meuleuse,soudure,fer a souder,tournevis,outil,outils,compresseur,مثقاب,ادوات,لحام",
        BABY to "bebe,poussette,couche,couches,biberon,berceau,jouet,رضيع,اطفال,عربه اطفال,لعبه,العاب اطفال",
        KITCHEN to "casserole,poele,marmite,vaisselle,blender,mixeur,robot cuisine,lunch box,juicer,cocotte,مطبخ,طنجره,خلاط,عصاره,اواني,حافظه الطعام",
        BEAUTY to "parfum,maquillage,creme,shampooing,serum,brosse chauffante,epilateur,lisseur,عطر,مكياج,كريم,شعر,تجميل",
        SPORTS to "velo,tapis roulant,haltere,musculation,ballon,fitness,camping,tente,دراجه,رياضه,تخييم",
        INDUSTRIAL to "groupe electrogene,machine industrielle,chariot elevateur,convoyeur,cnc,مولد كهرباء,رافعه,صناعي",
        AGRICULTURAL to "tracteur,irrigation,semence,engrais,motoculteur,couveuse,جرار,بذور,سماد,فلاحه,حاضنه,سقي"
    ).mapValues { (_, v) -> v.split(',').map(TextNorm::normalize) }

    fun hasWord(normalizedText: String, normalizedWord: String): Boolean =
        normalizedWord.isNotEmpty() && " $normalizedText ".let { t ->
            // «ال» التعريف والواو الملتصقة بالكلمة العربية
            t.contains(" $normalizedWord ") || t.contains(" ال$normalizedWord ") || t.contains(" و$normalizedWord ")
        }

    fun classify(title: String): String {
        val t = TextNorm.normalize(title)
        return words.mapValues { (_, w) -> w.filter { hasWord(t, it) }.sumOf { it.length } }
            .filterValues { it > 0 }.maxByOrNull { it.value }?.key?.key ?: UNKNOWN
    }
}

data class GoodsRule(val categoryKey: String?, val include: List<String>, val exclude: List<String>) {
    fun matches(title: String): Boolean {
        val t = TextNorm.normalize(title)
        if (exclude.any { GoodsClassifier.hasWord(t, TextNorm.normalize(it)) }) return false
        return include.any { GoodsClassifier.hasWord(t, TextNorm.normalize(it)) } ||
            (categoryKey != null && GoodsClassifier.classify(title) == categoryKey)
    }
}

data class GoodsObservation(val total: Int, val matchPercent: Int?, val distribution: Map<String, Int>, val heading: String?)
enum class GoodsDrift { SECTION_CONTENT_CHANGED, HEADING_CHANGED, DISTRIBUTION_CHANGED }

object GoodsMonitor {
    private const val MIN_ITEMS = 5

    fun observe(titles: List<String>, rule: GoodsRule?, heading: String?) = GoodsObservation(
        total = titles.size,
        matchPercent = if (rule == null || titles.isEmpty()) null else titles.count(rule::matches) * 100 / titles.size,
        distribution = titles.groupingBy(GoodsClassifier::classify).eachCount(), heading = heading
    )

    fun drift(old: GoodsObservation?, new: GoodsObservation): Set<GoodsDrift> {
        if (old == null || old.total == 0 || new.total == 0) return emptySet()
        val out = mutableSetOf<GoodsDrift>()
        if (old.heading != null && old.heading != new.heading) out += GoodsDrift.HEADING_CHANGED
        if (old.total < MIN_ITEMS || new.total < MIN_ITEMS) return out
        val a = old.matchPercent; val b = new.matchPercent
        if (a != null && b != null && a >= 60 && b < 50 && a - b >= 30) out += GoodsDrift.SECTION_CONTENT_CHANGED
        val distance = (old.distribution.keys + new.distribution.keys).sumOf {
            abs((old.distribution[it] ?: 0).toDouble() / old.total - (new.distribution[it] ?: 0).toDouble() / new.total)
        } / 2
        if (distance > 0.5) out += GoodsDrift.DISTRIBUTION_CHANGED
        return out
    }

    /** عنوان القسم بلا أرقام (عدد الإعلانات يتغير كل يوم ولا يعني تغيّر القسم). */
    fun headingOf(html: String): String? = Jsoup.parse(html).selectFirst("h1")?.text()
        ?.let(TextNorm::normalize)?.replace(Regex("""\d+"""), " ")?.replace(Regex("""\s+"""), " ")?.trim()?.ifEmpty { null }
}
