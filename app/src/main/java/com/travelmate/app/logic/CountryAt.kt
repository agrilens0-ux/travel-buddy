package com.travelmate.app.logic

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Plain rules of the Maps page layout (unit tested). */
object MapsLayout {
    /** The tiles in the row, left to right: two main actions and More (which holds My Places and the map tools). */
    val tiles = listOf("Save Place", "Offline Map", "More")
    /** What More holds, in order. Nothing was removed from the old four tiles. */
    val moreItems = listOf("My Places", "Import GPX or KML", "Export places as GPX", "Export places as KML",
        "Open this spot in Google Maps", "Open this spot in Organic Maps", "Open this spot in any maps app", "Get Organic Maps (offline maps)")
    /** The "Take me back" row is only for people who saved a hotel. */
    fun showTakeMeBack(hasHotel: Boolean) = hasHotel
    fun takeMeBackLabel(hotelName: String?) = "Take me back to " + (hotelName?.trim()?.takeIf { it.isNotEmpty() } ?: "your hotel")
}

/**
 * Which country a map position is in, with no internet and no permission: the nearest of about 190 well known cities (capitals and the
 * places travellers go), if one is within [MAX_KM]. It is an approximation (near a border it can name the neighbour), so it is only used
 * for the label of a saved map, never for anything important. A position far from every listed city gives null and the caller keeps what it had.
 * Replaces "the phone's network country", which was wrong for a map saved in advance (a Hanoi map saved at home is Vietnam).
 */
object CountryAt {
    const val MAX_KM = 300.0

    /** "iso lat lon" per city, the iso being the lower case two letter country code. */
    private val cities: List<Triple<String, Double, Double>> by lazy {
        TABLE.trimIndent().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { l ->
            val p = l.split(' ')
            Triple(p[0], p[1].toDouble(), p[2].toDouble())
        }.toList()
    }

    /** The two letter lower case country code at [lat], [lon], or null when no listed city is near. */
    fun of(lat: Double, lon: Double): String? {
        if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        var best: String? = null
        var bestKm = Double.MAX_VALUE
        for ((iso, la, lo) in cities) {
            val d = km(lat, lon, la, lo)
            if (d < bestKm) { bestKm = d; best = iso }
        }
        return if (bestKm <= MAX_KM) best else null
    }

    /** The country of the middle of a box [south, west, north, east]. */
    fun ofBox(south: Double, west: Double, north: Double, east: Double): String? = of((south + north) / 2, (west + east) / 2)

    /** The country to store for a saved map: the one at its centre, else [fallback] (what was known before). */
    fun forSavedMap(box: DoubleArray?, fallback: String): String =
        box?.takeIf { it.size == 4 }?.let { ofBox(it[0], it[1], it[2], it[3]) } ?: fallback

    private fun km(a: Double, b: Double, c: Double, d: Double): Double {
        val r = Math.PI / 180
        val h = sin((c - a) * r / 2).let { it * it } + cos(a * r) * cos(c * r) * sin((d - b) * r / 2).let { it * it }
        return 12742.0 * asin(min(1.0, sqrt(h)))
    }

    private const val TABLE = """
        vn 21.03 105.85
        vn 10.78 106.70
        vn 16.05 108.20
        vn 16.47 107.59
        vn 11.94 108.44
        la 17.97 102.60
        la 19.89 102.14
        kh 11.56 104.92
        kh 13.36 103.86
        th 13.75 100.50
        th 18.79 98.98
        th 7.88 98.39
        th 9.14 99.33
        mm 16.87 96.20
        mm 21.97 96.08
        my 3.14 101.69
        my 5.42 100.33
        my 1.49 103.74
        my 5.98 116.07
        sg 1.35 103.82
        id -6.21 106.85
        id -8.65 115.22
        id -7.80 110.37
        id -7.25 112.75
        ph 14.60 120.98
        ph 10.31 123.89
        ph 8.48 124.65
        ph 9.74 118.74
        bn 4.89 114.94
        cn 39.90 116.40
        cn 31.23 121.47
        cn 23.13 113.26
        cn 30.57 104.07
        cn 34.34 108.94
        cn 22.54 114.06
        cn 30.27 120.15
        cn 25.04 102.71
        cn 43.88 87.62
        cn 29.65 91.13
        hk 22.32 114.17
        mo 22.20 113.54
        tw 25.03 121.57
        tw 22.63 120.30
        jp 35.68 139.69
        jp 34.69 135.50
        jp 35.01 135.77
        jp 43.06 141.35
        jp 33.59 130.40
        jp 26.21 127.68
        jp 34.39 132.46
        kr 37.57 126.98
        kr 35.18 129.08
        kr 33.50 126.53
        kp 39.02 125.75
        mn 47.89 106.91
        np 27.72 85.32
        in 28.61 77.21
        in 19.08 72.88
        in 12.97 77.59
        in 13.08 80.27
        in 22.57 88.36
        in 17.39 78.49
        in 26.91 75.79
        in 15.50 73.83
        in 9.93 76.27
        in 25.32 82.99
        in 30.73 76.78
        in 23.02 72.57
        in 34.08 74.80
        in 11.00 76.96
        lk 6.93 79.86
        lk 7.29 80.63
        mv 4.18 73.51
        bd 23.81 90.41
        bd 22.34 91.83
        bt 27.47 89.64
        pk 33.68 73.05
        pk 24.86 67.01
        pk 31.55 74.34
        af 34.53 69.17
        ir 35.69 51.39
        ir 32.65 51.67
        iq 33.31 44.37
        sy 33.51 36.28
        lb 33.89 35.50
        il 31.77 35.21
        il 32.08 34.78
        ps 31.90 35.20
        jo 31.95 35.93
        jo 29.53 35.01
        sa 24.71 46.68
        sa 21.54 39.17
        sa 21.42 39.83
        ae 25.20 55.27
        ae 24.45 54.38
        qa 25.29 51.53
        kw 29.38 47.99
        bh 26.23 50.59
        om 23.59 58.41
        ye 15.37 44.19
        tr 41.01 28.98
        tr 39.93 32.86
        tr 36.89 30.71
        tr 38.42 27.14
        ge 41.72 44.79
        am 40.18 44.51
        az 40.41 49.87
        kz 51.17 71.43
        kz 43.24 76.89
        uz 41.30 69.24
        uz 39.65 66.96
        kg 42.87 74.59
        tj 38.56 68.77
        tm 37.96 58.33
        ru 55.76 37.62
        ru 59.93 30.34
        ru 56.84 60.60
        ru 55.03 82.92
        ru 43.12 131.89
        ru 48.48 135.07
        by 53.90 27.57
        ua 50.45 30.52
        ua 46.48 30.73
        ua 49.84 24.03
        md 47.01 28.86
        ro 44.43 26.10
        ro 46.77 23.59
        bg 42.70 23.32
        bg 43.21 27.91
        rs 44.79 20.45
        hr 45.81 15.98
        hr 43.51 16.44
        hr 42.65 18.09
        si 46.06 14.51
        ba 43.86 18.41
        me 42.44 19.26
        al 41.33 19.82
        mk 41.99 21.43
        xk 42.66 21.17
        gr 37.98 23.73
        gr 40.64 22.94
        gr 35.34 25.14
        cy 35.19 33.38
        mt 35.90 14.51
        it 41.90 12.50
        it 45.46 9.19
        it 45.44 12.33
        it 43.77 11.26
        it 40.85 14.27
        it 38.12 13.36
        it 39.22 9.12
        sm 43.94 12.45
        va 41.90 12.45
        ch 46.95 7.45
        ch 47.38 8.54
        ch 46.20 6.14
        li 47.14 9.52
        at 48.21 16.37
        at 47.27 11.40
        at 47.80 13.04
        de 52.52 13.40
        de 48.14 11.58
        de 50.11 8.68
        de 53.55 9.99
        de 50.94 6.96
        de 51.05 13.74
        cz 50.08 14.44
        sk 48.15 17.11
        hu 47.50 19.04
        pl 52.23 21.01
        pl 50.06 19.94
        pl 54.35 18.65
        lt 54.69 25.28
        lv 56.95 24.11
        ee 59.44 24.75
        fi 60.17 24.94
        fi 66.50 25.72
        se 59.33 18.07
        se 57.71 11.97
        no 59.91 10.75
        no 60.39 5.32
        no 69.65 18.96
        dk 55.68 12.57
        is 64.15 -21.94
        fo 62.01 -6.77
        gl 64.18 -51.72
        nl 52.37 4.90
        be 50.85 4.35
        lu 49.61 6.13
        fr 48.86 2.35
        fr 43.30 5.37
        fr 45.76 4.84
        fr 43.70 7.27
        fr 44.84 -0.58
        fr 48.57 7.75
        fr 47.22 -1.55
        mc 43.74 7.42
        ad 42.51 1.52
        es 40.42 -3.70
        es 41.39 2.17
        es 37.39 -5.98
        es 39.47 -0.38
        es 28.12 -15.43
        es 39.57 2.65
        pt 38.72 -9.14
        pt 41.15 -8.61
        pt 37.02 -7.93
        pt 32.65 -16.91
        gb 51.51 -0.13
        gb 53.48 -2.24
        gb 55.95 -3.19
        gb 55.86 -4.25
        gb 51.48 -3.18
        gb 54.60 -5.93
        ie 53.35 -6.26
        ie 51.90 -8.47
        ma 33.57 -7.59
        ma 31.63 -8.00
        ma 34.02 -6.84
        dz 36.75 3.06
        tn 36.81 10.18
        ly 32.89 13.19
        eg 30.04 31.24
        eg 31.20 29.92
        eg 25.69 32.64
        eg 27.91 34.33
        sd 15.50 32.56
        et 9.03 38.75
        er 15.32 38.93
        dj 11.59 43.15
        so 2.05 45.32
        ke -1.29 36.82
        ke -4.04 39.67
        ug 0.35 32.58
        rw -1.95 30.06
        tz -6.79 39.21
        tz -3.37 36.68
        tz -6.16 35.75
        mg -18.88 47.51
        mu -20.16 57.50
        sc -4.62 55.45
        mz -25.97 32.57
        zm -15.39 28.32
        zw -17.83 31.05
        mw -13.96 33.79
        bw -24.65 25.91
        na -22.56 17.08
        za -33.92 18.42
        za -26.20 28.05
        za -29.86 31.02
        sz -26.31 31.14
        ls -29.31 27.48
        ao -8.84 13.23
        cd -4.44 15.27
        cg -4.27 15.28
        ga 0.39 9.45
        cm 3.85 11.50
        ng 6.52 3.38
        ng 9.08 7.40
        gh 5.60 -0.19
        ci 5.36 -4.01
        sn 14.72 -17.47
        ml 12.64 -8.00
        ne 13.51 2.11
        bf 12.37 -1.52
        gm 13.45 -16.58
        gn 9.64 -13.58
        sl 8.48 -13.23
        lr 6.30 -10.80
        tg 6.13 1.22
        bj 6.50 2.63
        td 12.13 15.06
        cv 14.93 -23.51
        mr 18.09 -15.98
        us 38.91 -77.04
        us 40.71 -74.01
        us 34.05 -118.24
        us 41.88 -87.63
        us 37.77 -122.42
        us 25.76 -80.19
        us 29.76 -95.37
        us 36.17 -115.14
        us 47.61 -122.33
        us 33.75 -84.39
        us 42.36 -71.06
        us 39.74 -104.99
        us 21.31 -157.86
        us 61.22 -149.90
        us 29.95 -90.07
        us 32.72 -117.16
        us 36.16 -86.78
        us 44.98 -93.27
        ca 45.42 -75.70
        ca 43.65 -79.38
        ca 45.50 -73.57
        ca 49.28 -123.12
        ca 51.05 -114.07
        ca 53.55 -113.49
        ca 44.65 -63.57
        mx 19.43 -99.13
        mx 21.16 -86.85
        mx 20.67 -103.35
        mx 25.69 -100.32
        mx 32.52 -117.04
        mx 20.97 -89.62
        gt 14.63 -90.51
        bz 17.25 -88.77
        sv 13.69 -89.19
        hn 14.07 -87.19
        ni 12.13 -86.25
        cr 9.93 -84.08
        pa 8.98 -79.52
        cu 23.11 -82.37
        jm 18.00 -76.79
        ht 18.59 -72.31
        do 18.49 -69.93
        pr 18.47 -66.11
        bs 25.04 -77.35
        bb 13.10 -59.61
        tt 10.66 -61.51
        co 4.71 -74.07
        co 6.24 -75.58
        co 10.39 -75.48
        ve 10.48 -66.90
        ec -0.18 -78.47
        ec -2.17 -79.92
        pe -12.05 -77.04
        pe -13.53 -71.97
        bo -16.50 -68.15
        bo -17.78 -63.18
        cl -33.45 -70.67
        cl -53.16 -70.91
        ar -34.60 -58.38
        ar -31.42 -64.18
        ar -32.89 -68.84
        ar -54.80 -68.30
        uy -34.90 -56.16
        py -25.26 -57.58
        br -15.79 -47.88
        br -22.91 -43.17
        br -23.55 -46.63
        br -12.97 -38.51
        br -3.12 -60.02
        br -8.05 -34.88
        br -25.43 -49.27
        gy 6.80 -58.16
        sr 5.85 -55.20
        au -33.87 151.21
        au -37.81 144.96
        au -27.47 153.03
        au -31.95 115.86
        au -34.93 138.60
        au -12.46 130.84
        au -42.88 147.33
        au -16.92 145.77
        au -35.28 149.13
        nz -36.85 174.76
        nz -41.29 174.78
        nz -43.53 172.64
        nz -45.03 168.66
        fj -18.14 178.44
        pg -9.44 147.18
        nc -22.27 166.46
        pf -17.54 -149.57
        ws -13.83 -171.76
        to -21.14 -175.20
        vu -17.73 168.32
        gu 13.44 144.79
    """
}
