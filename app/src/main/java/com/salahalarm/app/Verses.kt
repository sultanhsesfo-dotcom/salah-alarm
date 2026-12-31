package com.salahalarm.app

/** Short Quran verses for the widget. Arabic: Tanzil simple text. English: Pickthall (1930, public domain). */
object Verses {
    data class Verse(val ar: String, val en: String, val ref: String, val tag: Char)
    val ALL = listOf(
        Verse("وَاسْتَعِينُوا بِالصَّبْرِ وَالصَّلَاةِ ۚ وَإِنَّهَا لَكَبِيرَةٌ إِلَّا عَلَى الْخَاشِعِينَ", "Seek help in patience and prayer; and truly it is hard save for the humble-minded", "2:45", 'G'),
        Verse("فَاذْكُرُونِي أَذْكُرْكُمْ وَاشْكُرُوا لِي وَلَا تَكْفُرُونِ", "Therefore remember Me, I will remember you. Give thanks to Me, and reject not Me", "2:152", 'G'),
        Verse("يَا أَيُّهَا الَّذِينَ آمَنُوا اسْتَعِينُوا بِالصَّبْرِ وَالصَّلَاةِ ۚ إِنَّ اللَّهَ مَعَ الصَّابِرِينَ", "O ye who believe! Seek help in steadfastness and prayer. Lo! Allah is with the steadfast", "2:153", 'G'),
        Verse("الَّذِينَ آمَنُوا وَتَطْمَئِنُّ قُلُوبُهُمْ بِذِكْرِ اللَّهِ ۗ أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ", "Who have believed and whose hearts have rest in the remembrance of Allah. Verily in the remembrance of Allah do hearts find rest", "13:28", 'G'),
        Verse("إِنَّنِي أَنَا اللَّهُ لَا إِلَٰهَ إِلَّا أَنَا فَاعْبُدْنِي وَأَقِمِ الصَّلَاةَ لِذِكْرِي", "Lo! I, even I, am Allah, There is no Allah save Me. So serve Me and establish worship for My remembrance", "20:14", 'G'),
        Verse("فَإِنَّ مَعَ الْعُسْرِ يُسْرًا", "But lo! with hardship goeth ease", "94:5", 'G'),
        Verse("حَافِظُوا عَلَى الصَّلَوَاتِ وَالصَّلَاةِ الْوُسْطَىٰ وَقُومُوا لِلَّهِ قَانِتِينَ", "Be guardians of your prayers, and of the midmost prayer, and stand up with devotion to Allah", "2:238", 'G'),
        Verse("يَا أَيُّهَا الَّذِينَ آمَنُوا اذْكُرُوا اللَّهَ ذِكْرًا كَثِيرًا", "O ye who believe! Remember Allah with much remembrance", "33:41", 'G'),
        Verse("وَلَا تَهِنُوا وَلَا تَحْزَنُوا وَأَنْتُمُ الْأَعْلَوْنَ إِنْ كُنْتُمْ مُؤْمِنِينَ", "Faint not nor grieve, for ye will overcome them if ye are (indeed) believers", "3:139", 'G'),
        Verse("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ قَدْ أَفْلَحَ الْمُؤْمِنُونَ", "Successful indeed are the believers", "23:1", 'G'),
        Verse("الَّذِينَ هُمْ فِي صَلَاتِهِمْ خَاشِعُونَ", "Who are humble in their prayers", "23:2", 'G'),
        Verse("وَأَقِيمُوا الصَّلَاةَ وَآتُوا الزَّكَاةَ وَارْكَعُوا مَعَ الرَّاكِعِينَ", "Establish worship, pay the poor-due, and bow your heads with those who bow (in worship)", "2:43", 'G'),
        Verse("يَا أَيُّهَا الَّذِينَ آمَنُوا اصْبِرُوا وَصَابِرُوا وَرَابِطُوا وَاتَّقُوا اللَّهَ لَعَلَّكُمْ تُفْلِحُونَ", "O ye who believe! Endure, outdo all others in endurance, be ready, and observe your duty to Allah, in order that ye may succeed", "3:200", 'G'),
        Verse("۞ قُلْ يَا عِبَادِيَ الَّذِينَ أَسْرَفُوا عَلَىٰ أَنْفُسِهِمْ لَا تَقْنَطُوا مِنْ رَحْمَةِ اللَّهِ ۚ إِنَّ اللَّهَ يَغْفِرُ الذُّنُوبَ جَمِيعًا ۚ إِنَّهُ هُوَ الْغَفُورُ الرَّحِيمُ", "Say: O My slaves who have been prodigal to their own hurt! Despair not of the mercy of Allah, Who forgiveth all sins. Lo! He is the Forgiving, the Merciful", "39:53", 'G'),
        Verse("وَلَقَدْ خَلَقْنَا الْإِنْسَانَ وَنَعْلَمُ مَا تُوَسْوِسُ بِهِ نَفْسُهُ ۖ وَنَحْنُ أَقْرَبُ إِلَيْهِ مِنْ حَبْلِ الْوَرِيدِ", "We verily created man and We know what his soul whispereth to him, and We are nearer to him than his jugular vein", "50:16", 'G'),
        Verse("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ قُلْ هُوَ اللَّهُ أَحَدٌ", "Say: He is Allah, the One", "112:1", 'G'),
        Verse("فَبِأَيِّ آلَاءِ رَبِّكُمَا تُكَذِّبَانِ", "Which is it, of the favours of your Lord, that ye deny", "55:13", 'G'),
        Verse("وَإِذَا سَأَلَكَ عِبَادِي عَنِّي فَإِنِّي قَرِيبٌ ۖ أُجِيبُ دَعْوَةَ الدَّاعِ إِذَا دَعَانِ ۖ فَلْيَسْتَجِيبُوا لِي وَلْيُؤْمِنُوا بِي لَعَلَّهُمْ يَرْشُدُونَ", "And when My servants question thee concerning Me, then surely I am nigh. I answer the prayer of the suppliant when he crieth unto Me. So let them hear My call and let them trust in Me, in order that they may be led aright", "2:186", 'G'),
        Verse("يَا أَيُّهَا الَّذِينَ آمَنُوا إِذَا نُودِيَ لِلصَّلَاةِ مِنْ يَوْمِ الْجُمُعَةِ فَاسْعَوْا إِلَىٰ ذِكْرِ اللَّهِ وَذَرُوا الْبَيْعَ ۚ ذَٰلِكُمْ خَيْرٌ لَكُمْ إِنْ كُنْتُمْ تَعْلَمُونَ", "O ye who believe! When the call is heard for the prayer of the day of congregation, haste unto remembrance of Allah and leave your trading. That is better for you if ye did but know", "62:9", 'F'),
        Verse("يَا أَيُّهَا الَّذِينَ آمَنُوا كُتِبَ عَلَيْكُمُ الصِّيَامُ كَمَا كُتِبَ عَلَى الَّذِينَ مِنْ قَبْلِكُمْ لَعَلَّكُمْ تَتَّقُونَ", "O ye who believe! Fasting is prescribed for you, even as it was prescribed for those before you, that ye may ward off (evil)", "2:183", 'R'),
        Verse("لَيْلَةُ الْقَدْرِ خَيْرٌ مِنْ أَلْفِ شَهْرٍ", "The Night of Power is better than a thousand months", "97:3", 'R'),
    )

    /** Changes every hour; Fridays and Ramadan add their own verses. */
    fun pick(friday: Boolean, ramadan: Boolean, now: Long = System.currentTimeMillis()): Verse {
        val pool = ALL.filter { it.tag == 'G' || (it.tag == 'F' && friday) || (it.tag == 'R' && ramadan) }
        return pool[((now / 3_600_000L) % pool.size).toInt()]
    }
}
