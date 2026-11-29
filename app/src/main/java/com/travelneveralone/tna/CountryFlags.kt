package com.travelneveralone.tna

/**
 * ISO-3166 alpha-3 -> flag emoji, for the citizenship picker. The flag is built
 * from the alpha-2 code (regional indicator letters). Covers every code in
 * [CountryNamesRU]. iOS twin: CountryFlags.swift - keep in step.
 */
object CountryFlags {
    // "ABWAW" = alpha-3 + alpha-2, space separated (keeps the table short).
    private val packed = """
        ABWAW AFGAF AGOAO AIAAI ALAAX ALBAL ANDAD AREAE ARGAR ARMAM ASMAS ATAAQ ATFTF ATGAG
        AUSAU AUTAT AZEAZ BDIBI BELBE BENBJ BESBQ BFABF BGDBD BGRBG BHRBH BHSBS BIHBA BLMBL
        BLRBY BLZBZ BMUBM BOLBO BRABR BRBBB BRNBN BTNBT BVTBV BWABW CAFCF CANCA CCKCC CHECH
        CHLCL CHNCN CIVCI CMRCM CODCD COGCG COKCK COLCO COMKM CPVCV CRICR CUBCU CUWCW CXRCX
        CYMKY CYPCY CZECZ DEUDE DJIDJ DMADM DNKDK DOMDO DZADZ ECUEC EGYEG ERIER ESHEH ESPES
        ESTEE ETHET FINFI FJIFJ FLKFK FRAFR FROFO FSMFM GABGA GBRGB GEOGE GGYGG GHAGH GIBGI
        GINGN GLPGP GMBGM GNBGW GNQGQ GRCGR GRDGD GRLGL GTMGT GUFGF GUMGU GUYGY HKGHK HMDHM
        HNDHN HRVHR HTIHT HUNHU IDNID IMNIM INDIN IOTIO IRLIE IRNIR IRQIQ ISLIS ISRIL ITAIT
        JAMJM JEYJE JORJO JPNJP KAZKZ KENKE KGZKG KHMKH KIRKI KNAKN KORKR KWTKW LAOLA LBNLB
        LBRLR LBYLY LCALC LIELI LKALK LSOLS LTULT LUXLU LVALV MACMO MAFMF MARMA MCOMC MDAMD
        MDGMG MDVMV MEXMX MHLMH MKDMK MLIML MLTMT MMRMM MNEME MNGMN MNPMP MOZMZ MRTMR MSRMS
        MTQMQ MUSMU MWIMW MYSMY MYTYT NAMNA NCLNC NERNE NFKNF NGANG NICNI NIUNU NLDNL NORNO
        NPLNP NRUNR NZLNZ OMNOM PAKPK PANPA PCNPN PERPE PHLPH PLWPW PNGPG POLPL PRIPR PRKKP
        PRTPT PRYPY PSEPS PYFPF QATQA REURE ROURO RUSRU RWARW SAUSA SDNSD SENSN SGPSG SGSGS
        SHNSH SJMSJ SLBSB SLESL SLVSV SMRSM SOMSO SPMPM SRBRS SSDSS STPST SURSR SVKSK SVNSI
        SWESE SWZSZ SXMSX SYCSC SYRSY TCATC TCDTD TGOTG THATH TJKTJ TKLTK TKMTM TLSTL TONTO
        TTOTT TUNTN TURTR TUVTV TWNTW TZATZ UGAUG UKRUA UMIUM URYUY USAUS UZBUZ VATVA VCTVC
        VENVE VGBVG VIRVI VNMVN VUTVU WLFWF WSMWS YEMYE ZAFZA ZMBZM ZWEZW
    """

    /** alpha-3 -> alpha-2. */
    val alpha2: Map<String, String> = packed.split(Regex("\\s+")).filter { it.length == 5 }
        .associate { it.take(3) to it.takeLast(2) }

    /** Russian name -> alpha-3, so a stored citizenship (kept as the name) finds its flag. */
    private val codeByName: Map<String, String> by lazy {
        CountryNamesRU.map.entries.associate { it.value to it.key }
    }

    /** Flag emoji for an alpha-3 code, or a white flag when unknown. */
    fun flagOfCode(code: String): String {
        val two = alpha2[code.uppercase()] ?: return "\uD83C\uDFF3\uFE0F"
        return buildString { two.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) } }
    }

    /** Flag emoji for a Russian country name ("Грузия" -> GE flag). */
    fun flag(name: String): String = codeByName[name]?.let { flagOfCode(it) } ?: "\uD83C\uDFF3\uFE0F"
}
