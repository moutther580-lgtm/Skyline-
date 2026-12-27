package com.awazparwaz.app.data

import android.content.Context

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Awaz Parwaz airport database.
 *
 * Curated starter airports plus OurAirports open data (public domain /
 * Unlicense, https://ourairports.com/data/), filtered to large/medium
 * airports with IATA codes and scheduled service, longest open runway.
 * Simulation only, not real navigation. See AIRPORT_DATA.md.
 */
data class Airport(
    val code: String,
    val name: String,
    val city: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val elevationFt: Int,
    val runwayHeading: Int,
    val runwayLengthM: Int,
    val region: String = "",
    val province: String = ""
) {
    val effectiveRegion: String get() = region.ifBlank { Airports.regionFor(country) }
}

object Airports {

    private val curated: List<Airport> = listOf(
        // ---- Pakistan ----
        Airport("LYP", "Faisalabad International Airport", "Faisalabad", "Pakistan", 31.3650, 72.9950, 614, 35, 2700, "South Asia", "Punjab"),
        Airport("LHE", "Allama Iqbal International Airport", "Lahore", "Pakistan", 31.5216, 74.4036, 712, 360, 3360, "South Asia", "Punjab"),
        Airport("KHI", "Jinnah International Airport", "Karachi", "Pakistan", 24.9065, 67.1608, 100, 70, 3400, "South Asia", "Sindh"),
        Airport("ISB", "Islamabad International Airport", "Islamabad", "Pakistan", 33.5490, 73.0990, 1750, 100, 3657, "South Asia", "Islamabad Capital Territory"),
        Airport("MUX", "Multan International Airport", "Multan", "Pakistan", 30.2032, 71.4191, 403, 180, 2743, "South Asia", "Punjab"),
        Airport("PEW", "Bacha Khan International Airport", "Peshawar", "Pakistan", 33.9939, 71.5146, 1158, 170, 2743, "South Asia", "Khyber Pakhtunkhwa"),
        Airport("UET", "Quetta International Airport", "Quetta", "Pakistan", 30.2514, 66.9378, 5267, 130, 3649, "South Asia", "Balochistan"),
        Airport("SKT", "Sialkot International Airport", "Sialkot", "Pakistan", 32.5356, 74.3639, 810, 40, 3600, "South Asia", "Punjab"),
        Airport("KDU", "Skardu Airport", "Skardu", "Pakistan", 35.3355, 75.5360, 7316, 140, 3658, "South Asia", "Gilgit-Baltistan"),
        Airport("GIL", "Gilgit Airport", "Gilgit", "Pakistan", 35.9188, 74.3336, 4796, 70, 1646, "South Asia", "Gilgit-Baltistan"),

        Airport("BHV", "Bahawalpur Airport", "Bahawalpur", "Pakistan", 29.3481, 71.7180, 392, 80, 2800, "South Asia", "Punjab"),
        Airport("CJL", "Chitral Airport", "Chitral", "Pakistan", 35.8866, 71.8006, 4920, 20, 1750, "South Asia", "Khyber Pakhtunkhwa"),
        Airport("DBA", "Dalbandin Airport", "Dalbandin", "Pakistan", 28.8783, 64.4000, 2785, 120, 2000, "South Asia", "Balochistan"),
        Airport("DEA", "Dera Ghazi Khan Airport", "Dera Ghazi Khan", "Pakistan", 29.9610, 70.4859, 492, 180, 1800, "South Asia", "Punjab"),
        Airport("DSK", "Dera Ismail Khan Airport", "Dera Ismail Khan", "Pakistan", 31.9094, 70.8966, 594, 120, 1524, "South Asia", "Khyber Pakhtunkhwa"),
        Airport("GWD", "Gwadar International Airport", "Gwadar", "Pakistan", 25.2333, 62.3254, 98, 60, 3658, "South Asia", "Balochistan"),
        Airport("HDD", "Hyderabad Airport", "Hyderabad", "Pakistan", 25.3181, 68.3661, 135, 20, 2134, "South Asia", "Sindh"),
        Airport("JAG", "Jacobabad Airport", "Jacobabad", "Pakistan", 28.2862, 68.4503, 184, 170, 3048, "South Asia", "Sindh"),
        Airport("JIW", "Jiwani Airport", "Jiwani", "Pakistan", 25.0678, 61.8056, 187, 40, 1798, "South Asia", "Balochistan"),
        Airport("KDD", "Khuzdar Airport", "Khuzdar", "Pakistan", 27.7908, 66.6483, 4019, 60, 1524, "South Asia", "Balochistan"),
        Airport("MJD", "Moenjodaro Airport", "Moenjodaro", "Pakistan", 27.3356, 68.1431, 154, 80, 1981, "South Asia", "Sindh"),
        Airport("MFG", "Muzaffarabad Airport", "Muzaffarabad", "Pakistan", 34.3333, 73.5083, 2697, 10, 1829, "South Asia", "Azad Kashmir"),
        Airport("WNS", "Nawabshah Airport", "Nawabshah", "Pakistan", 26.2194, 68.3900, 95, 20, 2743, "South Asia", "Sindh"),
        Airport("ORW", "Ormara Airport", "Ormara", "Pakistan", 25.2744, 64.5864, 66, 70, 1524, "South Asia", "Balochistan"),
        Airport("PJG", "Panjgur Airport", "Panjgur", "Pakistan", 26.9544, 64.1325, 3289, 90, 1524, "South Asia", "Balochistan"),
        Airport("PAJ", "Parachinar Airport", "Parachinar", "Pakistan", 33.9017, 70.0714, 5800, 140, 1372, "South Asia", "Khyber Pakhtunkhwa"),
        Airport("PSI", "Pasni Airport", "Pasni", "Pakistan", 25.2906, 63.3450, 33, 90, 1981, "South Asia", "Balochistan"),
        Airport("RYK", "Shaikh Zayed International Airport", "Rahim Yar Khan", "Pakistan", 28.3839, 70.2796, 273, 10, 3000, "South Asia", "Punjab"),
        Airport("RAZ", "Rawalakot Airport", "Rawalakot", "Pakistan", 33.8497, 73.7983, 5500, 10, 1372, "South Asia", "Azad Kashmir"),
        Airport("SDT", "Saidu Sharif Airport", "Saidu Sharif", "Pakistan", 34.8136, 72.3528, 3113, 50, 1829, "South Asia", "Khyber Pakhtunkhwa"),
        Airport("SKZ", "Sukkur Airport", "Sukkur", "Pakistan", 27.7219, 68.7917, 196, 140, 2743, "South Asia", "Sindh"),
        Airport("TUK", "Turbat International Airport", "Turbat", "Pakistan", 25.9864, 63.0303, 414, 80, 2134, "South Asia", "Balochistan"),
        Airport("PZH", "Zhob Airport", "Zhob", "Pakistan", 31.3584, 69.4636, 4633, 50, 1829, "South Asia", "Balochistan"),
        Airport("BNP", "Bannu Airport", "Bannu", "Pakistan", 32.9722, 70.5278, 1325, 90, 1524, "South Asia", "Khyber Pakhtunkhwa"),
        Airport("OHT", "Kohat Airport", "Kohat", "Pakistan", 33.5728, 71.4361, 1648, 150, 1524, "South Asia", "Khyber Pakhtunkhwa"),
        Airport("SUL", "Sui Airport", "Sui", "Pakistan", 28.6433, 69.1783, 500, 90, 1524, "South Asia", "Balochistan"),
        Airport("WAF", "Wana Airport", "Wana", "Pakistan", 32.3000, 69.5833, 4500, 90, 1524, "South Asia", "Khyber Pakhtunkhwa"),

        // ---- Gulf ----
        Airport("DXB", "Dubai International Airport", "Dubai", "United Arab Emirates", 25.2532, 55.3657, 62, 120, 4000),
        Airport("AUH", "Zayed International Airport", "Abu Dhabi", "United Arab Emirates", 24.4330, 54.6511, 88, 130, 4100),
        Airport("SHJ", "Sharjah International Airport", "Sharjah", "United Arab Emirates", 25.3286, 55.5172, 111, 120, 4060),
        Airport("DOH", "Hamad International Airport", "Doha", "Qatar", 25.2731, 51.6081, 13, 160, 4850),
        Airport("MCT", "Muscat International Airport", "Muscat", "Oman", 23.5933, 58.2844, 48, 80, 4000),
        Airport("RUH", "King Khalid International Airport", "Riyadh", "Saudi Arabia", 24.9576, 46.6988, 2049, 150, 4205),
        Airport("JED", "King Abdulaziz International Airport", "Jeddah", "Saudi Arabia", 21.6796, 39.1565, 48, 160, 3800),
        Airport("DMM", "King Fahd International Airport", "Dammam", "Saudi Arabia", 26.4712, 49.7979, 72, 160, 4000),
        Airport("KWI", "Kuwait International Airport", "Kuwait City", "Kuwait", 29.2266, 47.9689, 206, 150, 3400),
        Airport("BAH", "Bahrain International Airport", "Manama", "Bahrain", 26.2708, 50.6336, 8, 120, 3964),

        // ---- India ----
        Airport("DEL", "Indira Gandhi International Airport", "Delhi", "India", 28.5562, 77.1000, 777, 100, 4430),
        Airport("BOM", "Chhatrapati Shivaji Maharaj International Airport", "Mumbai", "India", 19.0896, 72.8656, 39, 90, 3660),
        Airport("BLR", "Kempegowda International Airport", "Bengaluru", "India", 13.1986, 77.7066, 3000, 90, 4000),
        Airport("MAA", "Chennai International Airport", "Chennai", "India", 13.0600, 80.1700, 52, 70, 3658),
        Airport("HYD", "Rajiv Gandhi International Airport", "Hyderabad", "India", 17.2403, 78.4294, 2024, 90, 4260),
        Airport("CCU", "Netaji Subhas Chandra Bose International Airport", "Kolkata", "India", 22.6547, 88.4467, 16, 10, 3627),
        Airport("AMD", "Sardar Vallabhbhai Patel International Airport", "Ahmedabad", "India", 23.0772, 72.6347, 189, 50, 3505),

        // ---- Europe ----
        Airport("LHR", "London Heathrow Airport", "London", "United Kingdom", 51.4700, -0.4543, 83, 90, 3902),
        Airport("LGW", "London Gatwick Airport", "London", "United Kingdom", 51.1537, -0.1821, 202, 80, 3316),
        Airport("CDG", "Paris Charles de Gaulle Airport", "Paris", "France", 49.0097, 2.5479, 392, 90, 4200),
        Airport("FRA", "Frankfurt Airport", "Frankfurt", "Germany", 50.0379, 8.5622, 364, 70, 4000),
        Airport("AMS", "Amsterdam Airport Schiphol", "Amsterdam", "Netherlands", 52.3105, 4.7683, -11, 60, 3800),
        Airport("MAD", "Adolfo Suarez Madrid-Barajas Airport", "Madrid", "Spain", 40.4983, -3.5676, 2000, 140, 4350),
        Airport("BCN", "Josep Tarradellas Barcelona-El Prat Airport", "Barcelona", "Spain", 41.2974, 2.0833, 14, 60, 3352),
        Airport("FCO", "Rome Fiumicino Airport", "Rome", "Italy", 41.8003, 12.2500, 13, 160, 3900),
        Airport("ZRH", "Zurich Airport", "Zurich", "Switzerland", 47.4647, 8.5492, 1416, 140, 3700),
        Airport("VIE", "Vienna International Airport", "Vienna", "Austria", 48.1103, 16.5697, 600, 110, 3600),
        Airport("IST", "Istanbul Airport", "Istanbul", "Turkey", 41.2753, 28.7519, 325, 170, 4100),
        Airport("DUB", "Dublin Airport", "Dublin", "Ireland", 53.4214, -6.2701, 242, 100, 3110),
        Airport("CPH", "Copenhagen Airport", "Copenhagen", "Denmark", 55.6180, 12.6560, 17, 40, 3600),
        Airport("ARN", "Stockholm Arlanda Airport", "Stockholm", "Sweden", 59.6519, 17.9186, 137, 10, 3301),
        Airport("OSL", "Oslo Gardermoen Airport", "Oslo", "Norway", 60.1939, 11.1004, 681, 10, 3600),
        Airport("HEL", "Helsinki Airport", "Helsinki", "Finland", 60.3183, 24.9633, 179, 40, 3500),
        Airport("WAW", "Warsaw Chopin Airport", "Warsaw", "Poland", 52.1657, 20.9671, 362, 110, 3690),
        Airport("PRG", "Vaclav Havel Airport Prague", "Prague", "Czechia", 50.1008, 14.2632, 1247, 60, 3715),
        Airport("ATH", "Athens International Airport", "Athens", "Greece", 37.9364, 23.9445, 308, 30, 4000),
        Airport("LIS", "Lisbon Airport", "Lisbon", "Portugal", 38.7742, -9.1342, 374, 20, 3705),

        // ---- Americas ----
        Airport("JFK", "John F. Kennedy International Airport", "New York", "United States", 40.6413, -73.7781, 13, 40, 4423),
        Airport("LAX", "Los Angeles International Airport", "Los Angeles", "United States", 33.9416, -118.4085, 125, 240, 3685),
        Airport("ORD", "Chicago O'Hare International Airport", "Chicago", "United States", 41.9742, -87.9073, 672, 100, 3962),
        Airport("ATL", "Hartsfield-Jackson Atlanta International Airport", "Atlanta", "United States", 33.6407, -84.4277, 1026, 90, 3776),
        Airport("DFW", "Dallas/Fort Worth International Airport", "Dallas", "United States", 32.8998, -97.0403, 607, 180, 4085),
        Airport("MIA", "Miami International Airport", "Miami", "United States", 25.7959, -80.2870, 8, 90, 3968),
        Airport("SFO", "San Francisco International Airport", "San Francisco", "United States", 37.6213, -122.3790, 13, 100, 3618),
        Airport("SEA", "Seattle-Tacoma International Airport", "Seattle", "United States", 47.4502, -122.3088, 433, 160, 3627),
        Airport("YYZ", "Toronto Pearson International Airport", "Toronto", "Canada", 43.6777, -79.6248, 569, 50, 3389),
        Airport("YVR", "Vancouver International Airport", "Vancouver", "Canada", 49.1967, -123.1815, 13, 80, 3505),
        Airport("MEX", "Mexico City International Airport", "Mexico City", "Mexico", 19.4363, -99.0721, 7316, 50, 3963),
        Airport("GRU", "Sao Paulo/Guarulhos International Airport", "Sao Paulo", "Brazil", -23.4356, -46.4731, 2459, 90, 3700),
        Airport("EZE", "Ministro Pistarini International Airport", "Buenos Aires", "Argentina", -34.8222, -58.5358, 67, 110, 3300),
        Airport("SCL", "Arturo Merino Benitez International Airport", "Santiago", "Chile", -33.3930, -70.7858, 1555, 170, 3800),
        Airport("BOG", "El Dorado International Airport", "Bogota", "Colombia", 4.7016, -74.1469, 8361, 130, 3800),
        Airport("LIM", "Jorge Chavez International Airport", "Lima", "Peru", -12.0219, -77.1143, 113, 160, 3507),

        // ---- Asia ----
        Airport("SIN", "Singapore Changi Airport", "Singapore", "Singapore", 1.3644, 103.9915, 22, 20, 4000),
        Airport("KUL", "Kuala Lumpur International Airport", "Kuala Lumpur", "Malaysia", 2.7456, 101.7099, 69, 140, 4124),
        Airport("BKK", "Suvarnabhumi Airport", "Bangkok", "Thailand", 13.6900, 100.7501, 5, 10, 4000),
        Airport("HKG", "Hong Kong International Airport", "Hong Kong", "China", 22.3080, 113.9185, 28, 70, 3800),
        Airport("PEK", "Beijing Capital International Airport", "Beijing", "China", 40.0799, 116.6031, 116, 180, 3800),
        Airport("PVG", "Shanghai Pudong International Airport", "Shanghai", "China", 31.1443, 121.8083, 13, 170, 4000),
        Airport("HND", "Tokyo Haneda Airport", "Tokyo", "Japan", 35.5494, 139.7798, 21, 160, 3360),
        Airport("NRT", "Narita International Airport", "Tokyo", "Japan", 35.7720, 140.3929, 141, 160, 4000),
        Airport("ICN", "Incheon International Airport", "Seoul", "South Korea", 37.4602, 126.4407, 23, 150, 4000),
        Airport("TPE", "Taiwan Taoyuan International Airport", "Taipei", "Taiwan", 25.0797, 121.2342, 106, 50, 3660),
        Airport("MNL", "Ninoy Aquino International Airport", "Manila", "Philippines", 14.5086, 121.0194, 75, 60, 3737),
        Airport("CGK", "Soekarno-Hatta International Airport", "Jakarta", "Indonesia", -6.1256, 106.6559, 34, 70, 3660),
        Airport("HAN", "Noi Bai International Airport", "Hanoi", "Vietnam", 21.2142, 105.8022, 39, 110, 3800),
        Airport("SGN", "Tan Son Nhat International Airport", "Ho Chi Minh City", "Vietnam", 10.8188, 106.6520, 33, 70, 3800),
        Airport("KTM", "Tribhuvan International Airport", "Kathmandu", "Nepal", 27.6966, 85.3591, 4390, 20, 3350),
        Airport("DAC", "Hazrat Shahjalal International Airport", "Dhaka", "Bangladesh", 23.8433, 90.3978, 30, 140, 3200),
        Airport("CMB", "Bandaranaike International Airport", "Colombo", "Sri Lanka", 7.1808, 79.8841, 30, 40, 3441),

        // ---- Africa ----
        Airport("CAI", "Cairo International Airport", "Cairo", "Egypt", 30.1219, 31.4056, 382, 50, 4000),
        Airport("JNB", "O.R. Tambo International Airport", "Johannesburg", "South Africa", -26.1367, 28.2411, 5558, 30, 4421),
        Airport("CPT", "Cape Town International Airport", "Cape Town", "South Africa", -33.9715, 18.6021, 151, 10, 3200),
        Airport("NBO", "Jomo Kenyatta International Airport", "Nairobi", "Kenya", -1.3192, 36.9278, 5327, 60, 4117),
        Airport("LOS", "Murtala Muhammed International Airport", "Lagos", "Nigeria", 6.5774, 3.3212, 135, 180, 3900),
        Airport("ACC", "Kotoka International Airport", "Accra", "Ghana", 5.6052, -0.1667, 205, 210, 3403),
        Airport("ADD", "Addis Ababa Bole International Airport", "Addis Ababa", "Ethiopia", 8.9779, 38.7993, 7625, 70, 3800),
        Airport("CMN", "Mohammed V International Airport", "Casablanca", "Morocco", 33.3675, -7.5898, 656, 170, 3720),
        Airport("TUN", "Tunis-Carthage International Airport", "Tunis", "Tunisia", 36.8510, 10.2272, 22, 110, 3200),
        Airport("ALG", "Houari Boumediene Airport", "Algiers", "Algeria", 36.6910, 3.2154, 82, 50, 3500),

        // ---- Oceania ----
        Airport("SYD", "Sydney Kingsford Smith Airport", "Sydney", "Australia", -33.9399, 151.1753, 21, 160, 3962),
        Airport("MEL", "Melbourne Airport", "Melbourne", "Australia", -37.6690, 144.8410, 434, 160, 3657),
        Airport("BNE", "Brisbane Airport", "Brisbane", "Australia", -27.3842, 153.1175, 13, 10, 3560),
        Airport("PER", "Perth Airport", "Perth", "Australia", -31.9403, 115.9672, 67, 30, 3444),
        Airport("AKL", "Auckland Airport", "Auckland", "New Zealand", -37.0082, 174.7850, 23, 50, 3635),
        Airport("WLG", "Wellington Airport", "Wellington", "New Zealand", -41.3272, 174.8053, 42, 160, 2081),
        Airport("NAN", "Nadi International Airport", "Nadi", "Fiji", -17.7764, 177.4356, 59, 20, 3273)
        ,Airport("AAN", "Al Ain International Airport", "Al Ain", "United Arab Emirates", 24.2617, 55.6092, 869, 10, 4000),
        Airport("MED", "Prince Mohammad Bin Abdulaziz Airport", "Medina", "Saudi Arabia", 24.5534, 39.7051, 2151, 180, 4330),
        Airport("KBL", "Kabul International Airport", "Kabul", "Afghanistan", 34.5658, 69.2123, 5877, 110, 3500),
        Airport("IKA", "Imam Khomeini International Airport", "Tehran", "Iran", 35.4161, 51.1522, 3305, 110, 4200),
        Airport("GYD", "Heydar Aliyev International Airport", "Baku", "Azerbaijan", 40.4675, 50.0467, 10, 170, 4000),
        Airport("TAS", "Tashkent International Airport", "Tashkent", "Uzbekistan", 41.2579, 69.2812, 1417, 80, 4000),
        Airport("ALA", "Almaty International Airport", "Almaty", "Kazakhstan", 43.3521, 77.0405, 2234, 50, 4500),
        Airport("FRU", "Manas International Airport", "Bishkek", "Kyrgyzstan", 43.0613, 74.4776, 2090, 80, 4204),
        Airport("DYU", "Dushanbe International Airport", "Dushanbe", "Tajikistan", 38.5433, 68.8250, 2565, 90, 3100),
        Airport("MLE", "Velana International Airport", "Male", "Maldives", 4.1918, 73.5293, 6, 180, 3400),
        Airport("RGN", "Yangon International Airport", "Yangon", "Myanmar", 16.9073, 96.1332, 109, 30, 3414),
        Airport("PNH", "Phnom Penh International Airport", "Phnom Penh", "Cambodia", 11.5466, 104.8441, 40, 50, 3000),
        Airport("VTE", "Wattay International Airport", "Vientiane", "Laos", 17.9883, 102.5633, 564, 130, 3000),
        Airport("DPS", "Ngurah Rai International Airport", "Bali", "Indonesia", -8.7482, 115.1672, 14, 90, 3000),
        Airport("BRU", "Brussels Airport", "Brussels", "Belgium", 50.9010, 4.4856, 184, 70, 3638),
        Airport("MUC", "Munich Airport", "Munich", "Germany", 48.3538, 11.7861, 1487, 80, 4000),
        Airport("MAN", "Manchester Airport", "Manchester", "United Kingdom", 53.3537, -2.2750, 257, 50, 3048),
        Airport("EDI", "Edinburgh Airport", "Edinburgh", "United Kingdom", 55.9508, -3.3615, 135, 60, 2556),
        Airport("KEF", "Keflavik International Airport", "Reykjavik", "Iceland", 63.9850, -22.6056, 171, 20, 3065),
        Airport("YYC", "Calgary International Airport", "Calgary", "Canada", 51.1315, -114.0103, 3557, 170, 4267),
        Airport("YUL", "Montreal Trudeau International Airport", "Montreal", "Canada", 45.4706, -73.7408, 118, 60, 3353),
        Airport("BOS", "Boston Logan International Airport", "Boston", "United States", 42.3656, -71.0096, 20, 40, 3073),
        Airport("DEN", "Denver International Airport", "Denver", "United States", 39.8561, -104.6737, 5431, 170, 4877),
        Airport("LAS", "Harry Reid International Airport", "Las Vegas", "United States", 36.0840, -115.1537, 2181, 70, 4423),
        Airport("HNL", "Daniel K Inouye International Airport", "Honolulu", "United States", 21.3245, -157.9251, 13, 80, 3720),
        Airport("PTY", "Tocumen International Airport", "Panama City", "Panama", 9.0714, -79.3835, 135, 30, 3050),
        Airport("ADL", "Adelaide Airport", "Adelaide", "Australia", -34.9450, 138.5306, 20, 50, 3100),
        Airport("CHC", "Christchurch Airport", "Christchurch", "New Zealand", -43.4894, 172.5322, 123, 20, 3288)
    )

    @Volatile var all: List<Airport> = curated
        private set
    @Volatile private var byCodeMap: Map<String, Airport> = curated.associateBy { it.code }
    private var loaded = false
    /** Load bundled OurAirports pack (assets/airports_ourairports.tsv),
     *  organised by country/region in search. Curated entries win on
     *  duplicate IATA codes so Pakistan details stay rich. */
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        try {
            val extra = context.assets.open("airports_ourairports.tsv").bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val f = line.split("\t")
                    if (f.size < 10) null else Airport(f[0], f[1], f[2], f[3],
                        f[4].toDoubleOrNull() ?: return@mapNotNull null,
                        f[5].toDoubleOrNull() ?: return@mapNotNull null,
                        f[6].toIntOrNull() ?: 0, f[7].toIntOrNull() ?: 90,
                        f[8].toIntOrNull() ?: 2000, region = f.getOrNull(10) ?: "", province = f[9])
                }.toList()
            }
            val seen = curated.map { it.code }.toSet()
            val merged = (curated + extra.filter { it.code !in seen })
                .sortedWith(compareBy<Airport> { it.country != "Pakistan" }.thenBy { it.country }.thenBy { it.city })
            all = merged
            byCodeMap = merged.associateBy { it.code }
        } catch (e: Exception) { /* curated list remains */ }
    }
    val countries: List<String> get() = all.map { it.country }.distinct().sorted()
    val regions: List<String> get() = all.map { it.effectiveRegion }.distinct().sorted()
    val pakistan: List<Airport> get() = all.filter { it.country == "Pakistan" }
    fun regionFor(country: String): String = when (country) {
        "Pakistan", "India", "Nepal", "Bangladesh", "Sri Lanka", "Afghanistan", "Maldives" -> "South Asia"
        "United Arab Emirates", "Qatar", "Oman", "Saudi Arabia", "Kuwait", "Bahrain", "Iran" -> "Middle East"
        "United Kingdom", "France", "Germany", "Netherlands", "Spain", "Italy", "Switzerland", "Austria", "Turkey", "Ireland", "Denmark", "Sweden", "Norway", "Finland", "Poland", "Czechia", "Greece", "Portugal", "Belgium", "Iceland" -> "Europe"
        "United States", "Canada", "Mexico", "Panama" -> "North America"
        "Brazil", "Argentina", "Chile", "Colombia", "Peru" -> "South America"
        "Azerbaijan", "Kazakhstan", "Uzbekistan", "Kyrgyzstan", "Tajikistan" -> "Central Asia"
        "Egypt", "South Africa", "Kenya", "Nigeria", "Ghana", "Ethiopia", "Morocco", "Tunisia", "Algeria" -> "Africa"
        "Australia", "New Zealand", "Fiji" -> "Oceania"
        else -> "Asia"
    }
    fun search(query: String = "", country: String? = null, region: String? = null, pakistanOnly: Boolean = false, minRunwayM: Int = 0): List<Airport> {
        // Every word must match somewhere, so "lahore punjab" and
        // "karachi pakistan" work, not only single-field phrases.
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return all.filter { a ->
            (!pakistanOnly || a.country == "Pakistan") &&
            (country.isNullOrBlank() || a.country.equals(country, true)) &&
            (region.isNullOrBlank() || a.effectiveRegion.equals(region, true)) &&
            a.runwayLengthM >= minRunwayM &&
            tokens.all { token ->
                listOf(a.code, a.name, a.city, a.country, a.province, a.effectiveRegion)
                    .any { it.lowercase().contains(token) }
            }
        }.sortedWith(compareBy<Airport> { it.country != "Pakistan" }.thenBy { it.country }.thenBy { it.city })
    }
    fun byCode(code: String): Airport? = byCodeMap[code.trim().uppercase()]

    /** Great-circle distance in kilometres, using the haversine formula. */
    fun distanceKm(a: Airport, b: Airport): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        // Clamp: floating point can push h just past 1 near antipodes,
        // which would make sqrt(1 - h) NaN.
        val clampedH = h.coerceIn(0.0, 1.0)
        val c = 2 * atan2(sqrt(clampedH), sqrt(1.0 - clampedH))
        return earthRadiusKm * c
    }

    /** Initial bearing from [a] to [b], in degrees, normalised to 0..359. */
    fun bearingDeg(a: Airport, b: Airport): Int {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).roundToInt() % 360
    }
}
