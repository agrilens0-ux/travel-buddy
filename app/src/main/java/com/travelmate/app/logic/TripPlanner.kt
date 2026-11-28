package com.travelmate.app.logic

/**
 * Trip Planner: curated day-by-day itineraries that are bundled in the app, so they work with no internet.
 * They are written by hand from general travel knowledge. They are NOT live internet data.
 * All prices are rough mid-range estimates in US dollars, per person per day (sharing a room), and can be wrong.
 */
object TripPlanner {
    const val CHECKED = "2026-11"
    const val HONEST_NOTE = "Curated guide, prices are rough estimates, checked $CHECKED. Confirm before you pay."

    /** Rough cost for one person for one day, in US dollars. */
    data class Cost(val stay: Double, val food: Double, val transport: Double, val activities: Double) {
        val total: Double get() = stay + food + transport + activities
        operator fun plus(o: Cost) = Cost(stay + o.stay, food + o.food, transport + o.transport, activities + o.activities)
        fun times(n: Double) = Cost(stay * n, food * n, transport * n, activities * n)
    }

    data class Day(val title: String, val morning: String, val afternoon: String, val evening: String, val cost: Cost)

    data class Itinerary(
        val country: String, val title: String, val bestFor: String, val days: List<Day>, val tips: List<String>,
        val source: String = HONEST_NOTE, val lastChecked: String = CHECKED,
    )

    enum class Category(val label: String) { SIGHTS("Sights"), FOOD("Food"), NATURE("Nature"), CULTURE("Culture"), FUN("Fun"), SHOPPING("Shopping") }

    data class Thing(val name: String, val category: Category, val costUsd: Double, val note: String)

    private data class Base(val stay: Double, val food: Double, val transport: Double)

    private class Builder(val b: Base) {
        val days = mutableListOf<Day>()
        fun d(title: String, m: String, a: String, e: String, act: Double, transportExtra: Double = 0.0) {
            days += Day(title, m, a, e, Cost(b.stay, b.food, b.transport + transportExtra, act))
        }
    }

    private fun plan(iso: String, title: String, bestFor: String, base: Base, tips: List<String>, build: Builder.() -> Unit): Itinerary =
        Itinerary(iso, title, bestFor, Builder(base).apply(build).days.toList(), tips)

    private fun t(n: String, c: Category, usd: Double, note: String) = Thing(n, c, usd, note)

    // ---------------------------------------------------------------- content
    private val itineraries: List<Itinerary> = listOf(
        plan("vn", "Vietnam: Hanoi, Ha Long and Ho Chi Minh City", "Food, history, good value", Base(28.0, 14.0, 6.0), listOf(
            "Use a ride app (Grab) for taxis. It shows the price first.", "Cross roads slowly and steadily. Do not run.", "Carry some cash. Small shops and markets rarely take cards.",
        )) {
            d("Hanoi Old Quarter", "Walk around the Old Quarter and Hoan Kiem Lake.", "Visit the Temple of Literature.", "Street food: bun cha, then egg coffee.", 6.0)
            d("Hanoi history", "Ho Chi Minh Mausoleum area and One Pillar Pagoda.", "Hoa Lo Prison museum.", "Water puppet show.", 10.0)
            d("Ha Long Bay", "Bus or transfer to Ha Long Bay (about 3 hours).", "Boat cruise past the limestone islands, kayaking.", "Seafood dinner on the boat or in Ha Long.", 55.0, 15.0)
            d("Fly south", "Back to Hanoi, then a flight to Ho Chi Minh City.", "Check in, walk Dong Khoi street and the Notre-Dame Cathedral.", "Rooftop drink with a city view.", 6.0, 40.0)
            d("Ho Chi Minh City sights", "War Remnants Museum and Reunification Palace.", "Ben Thanh Market and a banh mi lunch.", "Dinner in District 1 or a food tour by scooter.", 14.0)
            d("Cu Chi or Mekong", "Half-day trip to the Cu Chi tunnels.", "Return and rest, or visit the Jade Emperor Pagoda.", "Last pho and a walk in Nguyen Hue walking street.", 22.0, 8.0)
        },
        plan("th", "Thailand: Bangkok, Chiang Mai and the islands", "Temples, beaches, food", Base(30.0, 15.0, 7.0), listOf(
            "Cover shoulders and knees at temples.", "Only use taxis with the meter on, or use Grab.", "Be careful with scooter hire. Many tourists get hurt.",
        )) {
            d("Bangkok temples", "Grand Palace and Wat Pho.", "Cross the river to Wat Arun by ferry.", "Street food in Chinatown (Yaowarat).", 18.0)
            d("Bangkok markets", "Jim Thompson House.", "Chatuchak Weekend Market, or a mall on weekdays.", "Rooftop view, or a Thai massage.", 15.0)
            d("Fly north", "Morning flight to Chiang Mai.", "Walk the old city and visit Wat Phra Singh.", "Night bazaar and khao soi noodles.", 4.0, 45.0)
            d("Elephants and hills", "Ethical elephant park visit (no riding).", "Doi Suthep temple on the hill.", "Cooking class or quiet dinner.", 60.0, 10.0)
            d("Fly to the islands", "Flight to Phuket or Krabi.", "Settle in and swim.", "Beach dinner and sunset.", 5.0, 45.0)
            d("Island day", "Boat trip to Phi Phi or the four islands.", "Snorkel, beach time.", "Seafood dinner. Early night before travel.", 35.0, 5.0)
        },
        plan("jp", "Japan: Tokyo, Kyoto and Osaka", "Culture, food, trains", Base(75.0, 30.0, 18.0), listOf(
            "Get an IC card (Suica or Pasmo) for trains and shops.", "Cash is still useful at small restaurants and temples.", "Do not tip. Keep quiet on trains.",
        )) {
            d("Tokyo old and new", "Senso-ji temple in Asakusa.", "Ueno park and museum, or Akihabara.", "Dinner in Shinjuku and the night view from the Metropolitan building (free).", 8.0)
            d("Tokyo modern", "Meiji Shrine and Harajuku.", "Shibuya crossing and Shibuya Sky.", "Izakaya (small pub) dinner.", 20.0)
            d("Bullet train to Kyoto", "Shinkansen to Kyoto (about 2h15).", "Fushimi Inari shrine and its red gates.", "Gion district walk at dusk.", 5.0, 100.0)
            d("Kyoto temples", "Kinkaku-ji (Golden Pavilion) and Ryoan-ji.", "Arashiyama bamboo grove and monkey park.", "Pontocho alley dinner.", 15.0)
            d("Nara and Osaka", "Nara park deer and Todai-ji temple.", "Train to Osaka. Osaka Castle outside view.", "Dotonbori street food: takoyaki, okonomiyaki.", 12.0, 8.0)
            d("Osaka fun", "Kuromon Market breakfast.", "Universal Studios, or Umeda Sky Building.", "Last night in Namba.", 55.0)
        },
        plan("sg", "Singapore: a compact city break", "Clean, easy, food and gardens", Base(110.0, 25.0, 6.0), listOf(
            "Hawker centres give the best food for the price.", "Fines are strict: no chewing gum import, no littering, no smoking in many places.", "Use the MRT. It is fast and cool.",
        )) {
            d("Marina Bay", "Merlion park and Marina Bay Sands from outside.", "Gardens by the Bay domes.", "Light show at the Gardens, then dinner at a hawker centre.", 25.0)
            d("Old Singapore", "Chinatown and the Buddha Tooth Relic Temple.", "Little India and Sri Veeramakaliamman Temple.", "Satay at Lau Pa Sat.", 5.0)
            d("Sentosa", "Beach and Sentosa gateway.", "Universal Studios or the beaches.", "Wings of Time show.", 55.0)
            d("Nature and zoo", "Botanic Gardens (free) and the Orchid Garden.", "Singapore Zoo or River Wonders.", "Night Safari.", 40.0, 4.0)
            d("Kampong Glam", "Sultan Mosque and Haji Lane.", "National Gallery or ArtScience Museum.", "Clarke Quay riverside dinner.", 22.0)
        },
        plan("ae", "United Arab Emirates: Dubai and Abu Dhabi", "Modern city, desert, shopping", Base(120.0, 30.0, 14.0), listOf(
            "Summer (June to September) is very hot. Plan indoor time in the afternoon.", "Dress modestly in mosques and public places.", "The Dubai Metro and Careem or Uber are easy ways to get around.",
        )) {
            d("Downtown Dubai", "Burj Khalifa observation deck (book early).", "Dubai Mall and the aquarium.", "Dubai Fountain show.", 50.0)
            d("Old Dubai", "Al Fahidi district and Dubai Museum area.", "Abra boat across the creek and the Gold and Spice souks.", "Dinner on the creek.", 6.0)
            d("Desert evening", "Free morning at the beach (Jumeirah).", "Desert safari pickup in the afternoon.", "Dune drive, camp dinner, show.", 55.0, 5.0)
            d("Abu Dhabi", "Sheikh Zayed Grand Mosque.", "Louvre Abu Dhabi.", "Corniche walk, return to Dubai.", 25.0, 30.0)
            d("Palm and marina", "Atlantis area and the Palm views.", "Dubai Marina walk.", "Dinner at JBR beach.", 20.0)
        },
        plan("in", "India: the Golden Triangle (Delhi, Agra, Jaipur)", "History, colour, food", Base(35.0, 12.0, 15.0), listOf(
            "Drink only bottled or filtered water.", "Use trains or a hired driver between cities. Book trains early.", "Agree a price before an auto-rickshaw ride, or use a ride app.",
        )) {
            d("Old Delhi", "Red Fort and Jama Masjid.", "Chandni Chowk lanes and street food (choose busy stalls).", "Dinner in a clean restaurant.", 10.0)
            d("New Delhi", "India Gate and Humayun's Tomb.", "Qutub Minar.", "Connaught Place and dinner.", 15.0)
            d("To Agra", "Train or car to Agra (about 2 to 4 hours).", "Agra Fort.", "Sunset view of the Taj Mahal from across the river (Mehtab Bagh).", 12.0, 25.0)
            d("Taj Mahal", "Taj Mahal at sunrise.", "Drive to Fatehpur Sikri on the way to Jaipur.", "Arrive in Jaipur, rest and eat.", 25.0, 40.0)
            d("Jaipur forts", "Amber Fort.", "City Palace and Jantar Mantar.", "Bazaar walk, local thali.", 22.0)
            d("Jaipur and back", "Hawa Mahal and Nahargarh Fort sunrise view.", "Shopping for textiles and jewellery.", "Transfer to Delhi or fly onward.", 8.0, 30.0)
        },
        plan("fr", "France: Paris and Normandy", "Art, food, famous sights", Base(120.0, 45.0, 10.0), listOf(
            "Say Bonjour when you enter a shop.", "Watch for pickpockets near the Eiffel Tower and on the metro.", "Many museums are free on the first Sunday of some months, but check first.",
        )) {
            d("Eiffel and Seine", "Eiffel Tower (book a time slot).", "Walk to Trocadero and along the Seine.", "River cruise at dusk.", 35.0)
            d("Louvre", "Louvre museum (book a time slot).", "Tuileries garden and Place de la Concorde.", "Dinner in Le Marais.", 25.0)
            d("Montmartre", "Sacre-Coeur and the artists' square.", "Musee d'Orsay.", "Bistro dinner.", 20.0)
            d("Versailles", "Train to Versailles Palace.", "Gardens of Versailles.", "Back in Paris. Latin Quarter walk.", 35.0, 8.0)
            d("Notre-Dame area", "Ile de la Cite and Sainte-Chapelle.", "Shakespeare and Company bookshop.", "Last cafe and crepes.", 18.0)
            d("Day trip", "Train to Rouen or Giverny.", "Gardens or cathedral.", "Return to Paris.", 25.0, 30.0)
        },
        plan("it", "Italy: Rome, Florence and Venice", "History, art, food", Base(115.0, 40.0, 14.0), listOf(
            "Book the Colosseum, Vatican and Uffizi ahead.", "Fast trains between cities are quick and easy.", "Many churches need covered shoulders and knees.",
        )) {
            d("Ancient Rome", "Colosseum, Forum and Palatine Hill.", "Pantheon and Piazza Navona.", "Pasta dinner in Trastevere.", 30.0)
            d("Vatican", "Vatican Museums and Sistine Chapel (book).", "St Peter's Basilica.", "Trevi Fountain at night.", 32.0)
            d("To Florence", "Fast train to Florence (about 1h30).", "Duomo area and Ponte Vecchio.", "Sunset at Piazzale Michelangelo.", 15.0, 35.0)
            d("Florence art", "Uffizi Gallery (book).", "Accademia and David statue.", "Tuscan steak dinner.", 45.0)
            d("To Venice", "Train to Venice (about 2 hours).", "Walk Rialto Bridge and St Mark's Square.", "Canal-side dinner.", 20.0, 40.0)
            d("Venice islands", "Vaporetto to Murano and Burano.", "Doge's Palace.", "Last spritz.", 30.0, 10.0)
        },
        plan("es", "Spain: Barcelona and Madrid", "Architecture, food, late nights", Base(100.0, 38.0, 12.0), listOf(
            "Lunch is the big meal, dinner is late (after 9 pm).", "Watch your bag in crowded places, especially in Barcelona.", "Book Sagrada Familia and Alhambra tickets ahead.",
        )) {
            d("Gaudi Barcelona", "Sagrada Familia (book).", "Park Guell.", "Tapas in Gracia.", 40.0)
            d("Old Barcelona", "Gothic Quarter and the cathedral.", "La Boqueria market and the beach.", "Dinner in El Born.", 12.0)
            d("Montjuic", "Cable car and Montjuic castle.", "Picasso Museum.", "Magic Fountain show.", 25.0)
            d("To Madrid", "Fast train to Madrid (about 2h40).", "Plaza Mayor and Puerta del Sol.", "Tapas crawl on Calle Cava Baja.", 5.0, 50.0)
            d("Madrid art", "Prado Museum.", "Retiro Park.", "Flamenco show.", 45.0)
            d("Day trip", "Train to Toledo.", "Old city and cathedral.", "Return to Madrid.", 30.0, 20.0)
        },
        plan("gb", "United Kingdom: London and Oxford", "History, museums, theatre", Base(140.0, 40.0, 14.0), listOf(
            "Tap a contactless card or phone on the Tube and buses. No ticket needed.", "Many big museums are free.", "Look right when you cross the road.",
        )) {
            d("Royal London", "Westminster Abbey, Big Ben and Parliament view.", "Walk St James's Park to Buckingham Palace.", "Pub dinner.", 30.0)
            d("Museums", "British Museum (free).", "National Gallery (free) and Trafalgar Square.", "West End show.", 60.0)
            d("Tower and river", "Tower of London.", "Tower Bridge and walk along the Thames.", "Borough Market food.", 38.0)
            d("Windsor or Oxford", "Train to Oxford (about 1 hour).", "Colleges and the Bodleian Library.", "Return to London.", 25.0, 30.0)
            d("Parks and markets", "Hyde Park and Kensington Gardens.", "Natural History Museum (free).", "Camden or Notting Hill evening.", 5.0)
        },
        plan("de", "Germany: Berlin and Munich", "History, beer, easy trains", Base(95.0, 35.0, 12.0), listOf(
            "Many shops are closed on Sunday.", "Cash is still common. Carry some.", "Trains are good but book ahead for lower fares.",
        )) {
            d("Berlin core", "Brandenburg Gate and the Reichstag dome (book, free).", "Holocaust Memorial and Checkpoint Charlie.", "Currywurst and a beer.", 5.0)
            d("Berlin history", "Berlin Wall memorial at Bernauer Strasse.", "Museum Island.", "Kreuzberg dinner.", 20.0)
            d("Berlin alternative", "East Side Gallery.", "Tempelhof field or a river cruise.", "Evening in Friedrichshain.", 18.0)
            d("To Munich", "Train to Munich (about 4 hours).", "Marienplatz and the glockenspiel.", "Beer hall dinner.", 12.0, 70.0)
            d("Munich sights", "Nymphenburg Palace.", "English Garden, river surfers.", "Hofbrauhaus.", 20.0)
            d("Neuschwanstein", "Train to Fussen.", "Neuschwanstein Castle (book).", "Return to Munich.", 30.0, 30.0)
        },
        plan("tr", "Turkey: Istanbul and Cappadocia", "History, food, landscapes", Base(55.0, 20.0, 9.0), listOf(
            "Bargain gently in the bazaars. Start at half the first price.", "Cover shoulders and knees, and take off shoes, in mosques.", "Use the Istanbulkart for local transport.",
        )) {
            d("Sultanahmet", "Hagia Sophia and the Blue Mosque.", "Topkapi Palace.", "Dinner with a view of the old city.", 30.0)
            d("Bazaars and Bosphorus", "Grand Bazaar and Spice Bazaar.", "Bosphorus ferry trip.", "Fish sandwich at Eminonu, tea in Karakoy.", 12.0)
            d("Fly to Cappadocia", "Flight to Kayseri or Nevsehir.", "Goreme open-air museum.", "Sunset at a viewpoint.", 20.0, 60.0)
            d("Balloons and valleys", "Hot air balloon at sunrise (book early, weather dependent).", "Rose Valley or Love Valley walk.", "Cave restaurant dinner.", 150.0)
            d("Underground and back", "Derinkuyu underground city.", "Pottery in Avanos.", "Evening flight to Istanbul.", 20.0, 60.0)
        },
        plan("id", "Indonesia: Bali", "Beaches, temples, rice terraces", Base(35.0, 14.0, 10.0), listOf(
            "Hire a driver for the day. It is cheap and handy.", "Dress modestly and wear a sarong at temples.", "Drink bottled water and avoid ice from unknown places.",
        )) {
            d("Ubud", "Tegallalang rice terraces.", "Ubud Monkey Forest and Ubud Palace.", "Balinese dance show.", 12.0)
            d("Temples and water", "Tirta Empul holy spring.", "Tegenungan waterfall.", "Dinner in Ubud.", 10.0, 6.0)
            d("East Bali", "Sunrise at Mount Batur (early start) or a quiet morning.", "Besakih temple or Tirta Gangga water palace.", "Rest and massage.", 40.0, 15.0)
            d("South coast", "Uluwatu temple.", "Beach time at Padang Padang.", "Kecak fire dance and seafood at Jimbaran.", 20.0, 10.0)
            d("Seminyak", "Beach and surf lesson.", "Shopping and cafes.", "Sunset drinks at Seminyak beach.", 25.0)
            d("Nusa Penida day", "Fast boat to Nusa Penida.", "Kelingking Beach viewpoint.", "Return by boat.", 55.0, 10.0)
        },
        plan("my", "Malaysia: Kuala Lumpur and Penang", "Food, mix of cultures, easy travel", Base(35.0, 12.0, 7.0), listOf(
            "Use Grab for taxis.", "Malls are air-conditioned. Great in the afternoon heat.", "Penang is the food capital. Eat at hawker stalls.",
        )) {
            d("Kuala Lumpur", "Petronas Twin Towers and KLCC park.", "Bukit Bintang and Pavilion mall.", "Jalan Alor street food.", 15.0)
            d("KL culture", "Batu Caves.", "Central Market and Chinatown (Petaling Street).", "KL Tower night view.", 8.0, 6.0)
            d("To Penang", "Flight or train to Penang.", "George Town street art walk.", "Gurney Drive hawker food.", 5.0, 30.0)
            d("Penang sights", "Kek Lok Si temple and Penang Hill.", "Clan jetties and Khoo Kongsi.", "Char kway teow and laksa.", 15.0)
            d("Free day", "Beach at Batu Ferringhi.", "Spice garden or museums.", "Last night market.", 12.0)
        },
        plan("us", "United States: New York City", "Big city sights, food, shows", Base(190.0, 55.0, 12.0), listOf(
            "Tip 18 to 20 percent in restaurants. It is expected.", "A subway ride costs a flat fare. Use contactless to pay.", "Prices shown on menus do not include tax or tip.",
        )) {
            d("Midtown", "Rockefeller Center and Top of the Rock.", "Grand Central, the Library and Bryant Park.", "Times Square at night.", 45.0)
            d("Downtown", "9/11 Memorial and Museum.", "Brooklyn Bridge walk.", "Dinner in DUMBO or Little Italy.", 40.0)
            d("Central Park and museums", "Central Park walk.", "Metropolitan Museum of Art.", "Broadway show (or discount tickets).", 130.0)
            d("Statue and harbour", "Ferry to the Statue of Liberty.", "Staten Island Ferry (free) at sunset.", "Greenwich Village dinner.", 30.0)
            d("High Line and food", "High Line walk and Chelsea Market.", "Whitney Museum or shopping in SoHo.", "Last slice of pizza.", 35.0)
        },
        plan("kr", "South Korea: Seoul and Busan", "Food, shopping, culture", Base(70.0, 22.0, 10.0), listOf(
            "Get a T-money card for metro and buses.", "Korean BBQ is better in a group of two or more.", "Google Maps is weak in Korea. Use Naver Map or Kakao Map.",
        )) {
            d("Palaces", "Gyeongbokgung Palace.", "Bukchon Hanok Village.", "Insadong tea and dinner.", 8.0)
            d("Modern Seoul", "Myeongdong food street.", "N Seoul Tower.", "Hongdae nightlife.", 14.0)
            d("DMZ day", "Guided half-day tour to the DMZ (book ahead).", "Return to Seoul. Gwangjang Market.", "Korean BBQ dinner.", 55.0)
            d("To Busan", "KTX fast train to Busan (about 2h40).", "Gamcheon Culture Village.", "Seafood at Jagalchi Market.", 12.0, 55.0)
            d("Busan coast", "Haedong Yonggungsa temple by the sea.", "Haeundae beach.", "Gwangalli beach night view.", 10.0, 6.0)
        },
        plan("pt", "Portugal: Lisbon and Porto", "Old towns, seafood, good value in Europe", Base(85.0, 28.0, 9.0), listOf(
            "Lisbon is very hilly. Wear comfortable shoes.", "Try pasteis de nata (custard tarts) fresh.", "Trains between Lisbon and Porto are fast and cheap if booked early.",
        )) {
            d("Alfama", "Sao Jorge Castle.", "Alfama lanes and the cathedral.", "Fado music dinner.", 20.0)
            d("Belem", "Belem Tower and Jeronimos Monastery.", "Pasteis de Belem and the riverside.", "Bairro Alto evening.", 22.0)
            d("Sintra", "Train to Sintra.", "Pena Palace and Quinta da Regaleira.", "Return to Lisbon.", 35.0, 8.0)
            d("To Porto", "Train to Porto (about 3 hours).", "Ribeira district and Dom Luis bridge.", "Francesinha sandwich dinner.", 10.0, 35.0)
            d("Porto classics", "Livraria Lello and Clerigos Tower.", "Port wine cellar tour across the river.", "Sunset by the river.", 28.0)
        },
        plan("ch", "Switzerland: Lucerne, Interlaken and Zermatt", "Mountains, lakes, scenic trains", Base(190.0, 60.0, 30.0), listOf(
            "A Swiss Travel Pass can save money if you ride many trains and boats. Check the maths first.", "Tap water is safe and tasty. Carry a bottle.", "Mountain trains and cable cars are costly. Pick one or two top views, not all.",
        )) {
            d("Lucerne", "Chapel Bridge and the old town.", "Lake Lucerne boat ride.", "Fondue dinner in the old town.", 25.0)
            d("Mount Pilatus or Rigi", "Train or cable car up Mount Rigi or Pilatus (clear day is best).", "Walk at the top, then come down.", "Quiet dinner by the lake.", 85.0, 15.0)
            d("To Interlaken", "Scenic train to Interlaken (about 2 hours).", "Walk by Lake Thun or Lake Brienz.", "Swiss dinner in town.", 10.0, 25.0)
            d("Jungfrau region", "Train into the Lauterbrunnen valley and Staubbach falls.", "Mountain train to Grindelwald or Wengen.", "Back to Interlaken.", 70.0, 20.0)
            d("To Zermatt", "Train to Zermatt, a car-free village.", "Walk in the village and see the Matterhorn.", "Early dinner and rest.", 15.0, 45.0)
            d("Matterhorn views", "Gornergrat train for the big view.", "Easy walk on a mountain path.", "Last Swiss chocolate and dinner.", 90.0, 10.0)
        },
        plan("lk", "Sri Lanka: Kandy, Sigiriya and the south coast", "Temples, tea hills, beaches, good value", Base(45.0, 14.0, 22.0), listOf(
            "Hire a car with a driver for the whole trip. It is cheap and handy.", "Cover shoulders and knees, and take off shoes, at temples.", "Roads are slow and winding. A 100 km trip can take 3 to 4 hours.",
        )) {
            d("Kandy", "Arrive in Kandy. Walk around Kandy Lake.", "Temple of the Tooth (Sri Dalada Maligawa).", "Cultural dance show.", 12.0)
            d("Tea and gardens", "Royal Botanic Gardens in Peradeniya.", "Visit a tea factory near Kandy.", "Rest and a local rice and curry dinner.", 14.0, 10.0)
            d("Sigiriya", "Drive to Sigiriya (about 3 hours).", "Climb Sigiriya Rock early or late, to avoid the heat.", "Quiet evening.", 35.0, 15.0)
            d("Dambulla and Ella train", "Dambulla cave temples.", "Drive to Nuwara Eliya or Ella.", "Early night in the hills.", 12.0, 20.0)
            d("Train and waterfalls", "Scenic train ride from Ella (book a seat early).", "Walk to Little Adam's Peak or Nine Arch Bridge.", "Dinner in Ella.", 8.0, 8.0)
            d("South coast", "Drive to the south coast beaches.", "Galle Fort walk.", "Seafood by the sea.", 8.0, 20.0)
        },
        plan("mv", "Maldives: a relaxed island stay", "Beach, snorkelling, rest", Base(170.0, 45.0, 25.0), listOf(
            "Resort islands cost far more than local islands. Check which you are booking.", "Transfers by speedboat or seaplane are often a big part of the cost. Ask what is included.", "Local islands have rules about dress and alcohol. Ask your host.",
        )) {
            d("Arrive and settle", "Land at Male and take your transfer to the island.", "Swim and rest.", "Dinner by the beach.", 5.0, 70.0)
            d("Snorkel the reef", "Snorkelling at the house reef.", "Free time on the beach.", "Sunset walk.", 20.0)
            d("Boat day", "Dolphin cruise or a sandbank trip.", "Snorkel with fish or turtles.", "Barbecue dinner.", 55.0, 5.0)
            d("Slow day", "Late breakfast and a spa or massage.", "Read, swim, kayak.", "Dinner with a sea view.", 30.0)
            d("Dive or fish", "Beginner dive, or a sunset fishing trip.", "Rest on the beach.", "Fresh fish dinner.", 60.0)
        },
        plan("au", "Australia: Sydney and the Whitsundays", "Harbour city, reef and beaches", Base(160.0, 50.0, 18.0), listOf(
            "Wear sunscreen and a hat. The sun is strong.", "Swim only between the red and yellow flags on patrolled beaches.", "Distances are huge. Fly between Sydney and Queensland.",
        )) {
            d("Sydney harbour", "Sydney Opera House tour or a walk around it.", "Royal Botanic Garden and Mrs Macquarie's Chair.", "Dinner at Circular Quay.", 30.0)
            d("Bridge and The Rocks", "The Rocks market and old streets.", "Harbour Bridge walk (outside) or the pylon lookout.", "Harbour ferry at dusk.", 25.0, 6.0)
            d("Bondi", "Ferry to Manly or bus to Bondi.", "Bondi to Coogee coastal walk.", "Fish and chips on the beach.", 10.0, 8.0)
            d("Fly north", "Fly to Hamilton Island or Airlie Beach.", "Settle in and swim.", "Sunset by the water.", 5.0, 150.0)
            d("Whitehaven Beach", "Boat trip to Whitehaven Beach.", "Hill Inlet lookout and swimming.", "Seafood dinner.", 130.0, 10.0)
            d("Reef day", "Boat to the Great Barrier Reef.", "Snorkel or dive.", "Rest and an early night.", 160.0)
        },
        plan("nz", "New Zealand: Queenstown and Milford Sound", "Mountains, lakes, outdoor days", Base(140.0, 45.0, 30.0), listOf(
            "The weather changes fast. Pack layers and a rain jacket.", "Book the Milford Sound cruise and any bungy or jet boat early in busy months.", "Driving is on the left. Mountain roads need time and care.",
        )) {
            d("Queenstown", "Walk the lake front and the town.", "Skyline gondola for the view.", "Burgers or lamb dinner by the lake.", 40.0)
            d("Lake and wine", "Lake Wakatipu cruise or the TSS Earnslaw steamship.", "Taste wines in Gibbston valley.", "Dinner in town.", 55.0, 10.0)
            d("Adventure day", "Jet boat or a bungy jump (optional).", "Easy walk at Arrowtown.", "Rest.", 90.0, 8.0)
            d("Milford Sound", "Early bus or drive to Milford Sound (about 4 hours each way).", "Cruise among the cliffs and waterfalls.", "Late return to Queenstown.", 85.0, 55.0)
            d("Glenorchy", "Drive to Glenorchy for lake and mountain views.", "Short walk in the valley.", "Last dinner in Queenstown.", 15.0, 15.0)
        },
        plan("at", "Austria: Vienna, Salzburg and Hallstatt", "Palaces, music, lake villages", Base(125.0, 40.0, 14.0), listOf(
            "Trains between Vienna, Salzburg and Hallstatt area are comfortable. Book early for lower fares.", "Hallstatt is small and busy at midday. Go early or stay the night.", "Many places are closed on Sunday, shops especially.",
        )) {
            d("Vienna palaces", "Schonbrunn Palace.", "Walk the Ringstrasse and the opera house.", "Coffee house and apple strudel.", 28.0)
            d("Vienna old town", "St Stephen's Cathedral and the old town.", "Belvedere gallery.", "Classical concert or a Heuriger wine tavern.", 35.0, 5.0)
            d("To Salzburg", "Train to Salzburg (about 2h30).", "Old town and Mozart's birthplace.", "Dinner under the fortress.", 15.0, 40.0)
            d("Salzburg views", "Hohensalzburg Fortress.", "Mirabell Gardens.", "Evening walk by the river.", 18.0)
            d("Hallstatt", "Train and ferry to Hallstatt (about 2 hours).", "Walk the village and the lake.", "Dinner by the lake.", 15.0, 35.0)
            d("Lake and salt mine", "Salt mine funicular and tour.", "Lake boat ride.", "Return to Salzburg or stay.", 40.0, 15.0)
        },
        plan("cz", "Czechia: Prague and Cesky Krumlov", "Old towns, castles, beer, good value", Base(75.0, 25.0, 8.0), listOf(
            "Beer is often cheaper than water. Enjoy it, but pace yourself.", "Watch your bag near the Astronomical Clock and in trams.", "Use a ride app or the metro. Avoid taxis hailed on the street.",
        )) {
            d("Old Town", "Old Town Square and the Astronomical Clock.", "Charles Bridge walk.", "Czech dinner: goulash and dumplings.", 12.0)
            d("Prague Castle", "Prague Castle and St Vitus Cathedral.", "Lesser Town and the Lennon Wall.", "Sunset from Petrin Hill.", 22.0)
            d("Jewish Quarter", "Jewish Quarter and its synagogues.", "Wenceslas Square.", "Beer hall dinner.", 20.0)
            d("To Cesky Krumlov", "Bus to Cesky Krumlov (about 3 hours).", "Castle and old town.", "Dinner by the river.", 15.0, 20.0)
            d("Krumlov and back", "River walk, or a paddle boat ride.", "Bus back to Prague.", "Last Czech beer.", 18.0, 20.0)
        },
        plan("gr", "Greece: Athens and Santorini", "Ancient sites, islands, sunsets", Base(115.0, 35.0, 14.0), listOf(
            "Go to the Acropolis early or late. Midday sun is hard.", "Ferries can be slow. Flights between Athens and the islands are quick.", "Book your Santorini stay early for a view. Prices are high in summer.",
        )) {
            d("Acropolis", "Acropolis and the Parthenon (book a time).", "Acropolis Museum.", "Dinner in Plaka.", 35.0)
            d("Athens old and new", "Ancient Agora and Temple of Hephaestus.", "Monastiraki flea market.", "Rooftop dinner with a view.", 18.0)
            d("Fly to Santorini", "Flight or ferry to Santorini.", "Settle in and walk in Fira.", "First sunset.", 5.0, 80.0)
            d("Oia", "Walk Fira to Oia on the cliff path.", "Explore Oia.", "Sunset in Oia (arrive early).", 8.0, 5.0)
            d("Sea and wine", "Boat trip to the volcano and hot springs.", "Taste wine at a vineyard.", "Seafood dinner.", 60.0, 5.0)
            d("Beach day", "Red Beach or Perissa black sand beach.", "Swim and rest.", "Last dinner by the sea.", 10.0, 10.0)
        },
    )

    private val things: Map<String, List<Thing>> = mapOf(
        "vn" to listOf(t("Hoan Kiem Lake and Old Quarter", Category.SIGHTS, 0.0, "Free walk in Hanoi"), t("Ha Long Bay cruise", Category.NATURE, 55.0, "Day cruise, lunch often included"),
            t("Cu Chi tunnels", Category.CULTURE, 20.0, "Half-day trip from Ho Chi Minh City"), t("Pho and banh mi", Category.FOOD, 3.0, "Cheap street meals"), t("Hoi An lantern town", Category.SIGHTS, 6.0, "Old town ticket, extra day if you have time")),
        "th" to listOf(t("Grand Palace Bangkok", Category.SIGHTS, 16.0, "Dress rules apply"), t("Floating and night markets", Category.SHOPPING, 0.0, "Free to enter, you pay for what you buy"),
            t("Ethical elephant park", Category.NATURE, 60.0, "Look for no-riding places"), t("Island boat trip", Category.FUN, 35.0, "Snorkel and beach"), t("Thai cooking class", Category.FOOD, 30.0, "Half day")),
        "jp" to listOf(t("Senso-ji temple", Category.CULTURE, 0.0, "Free to enter"), t("Fushimi Inari shrine", Category.SIGHTS, 0.0, "Free, go early or at night"), t("Shibuya Sky", Category.SIGHTS, 17.0, "City view at sunset"),
            t("Sushi and ramen counters", Category.FOOD, 12.0, "Lunch sets are the best value"), t("Universal Studios Japan", Category.FUN, 75.0, "Book ahead")),
        "sg" to listOf(t("Gardens by the Bay domes", Category.NATURE, 20.0, "Outdoor gardens are free"), t("Hawker centre meals", Category.FOOD, 4.0, "Chicken rice, laksa"),
            t("Night Safari", Category.FUN, 35.0, "Evening only"), t("Sentosa", Category.FUN, 50.0, "Pay per attraction"), t("Chinatown and Little India", Category.CULTURE, 0.0, "Free walk")),
        "ae" to listOf(t("Burj Khalifa deck", Category.SIGHTS, 45.0, "Cheaper if booked early"), t("Desert safari", Category.FUN, 50.0, "Dune drive, dinner, show"), t("Sheikh Zayed Mosque", Category.CULTURE, 0.0, "Free, modest dress"),
            t("Gold and Spice souks", Category.SHOPPING, 0.0, "Bargain for prices"), t("Louvre Abu Dhabi", Category.CULTURE, 17.0, "Art museum")),
        "in" to listOf(t("Taj Mahal", Category.SIGHTS, 17.0, "Foreigner ticket is much higher than local ticket, closed Fridays"), t("Amber Fort", Category.SIGHTS, 9.0, "Jaipur"), t("Red Fort", Category.SIGHTS, 6.0, "Delhi"),
            t("Thali meal", Category.FOOD, 3.0, "Set vegetarian plate"), t("Bazaar shopping", Category.SHOPPING, 0.0, "Bargain")),
        "fr" to listOf(t("Eiffel Tower", Category.SIGHTS, 30.0, "Summit price. Stairs are cheaper"), t("Louvre", Category.CULTURE, 24.0, "Book a time slot"), t("Versailles", Category.SIGHTS, 25.0, "Palace plus gardens"),
            t("Bakery and cafe breakfast", Category.FOOD, 7.0, "Croissant and coffee"), t("Seine cruise", Category.FUN, 18.0, "Evening is best")),
        "it" to listOf(t("Colosseum and Forum", Category.SIGHTS, 20.0, "Combined ticket"), t("Vatican Museums", Category.CULTURE, 25.0, "Book ahead"), t("Uffizi Gallery", Category.CULTURE, 28.0, "Book ahead"),
            t("Pizza and pasta", Category.FOOD, 12.0, "Avoid places next to big sights"), t("Venice vaporetto day pass", Category.FUN, 25.0, "Water bus")),
        "es" to listOf(t("Sagrada Familia", Category.SIGHTS, 30.0, "Book ahead"), t("Park Guell", Category.NATURE, 12.0, "Book ahead"), t("Prado Museum", Category.CULTURE, 17.0, "Free in the last two hours on most days"),
            t("Tapas evening", Category.FOOD, 25.0, "Share small plates"), t("Flamenco show", Category.FUN, 35.0, "Small venues are best")),
        "gb" to listOf(t("British Museum", Category.CULTURE, 0.0, "Free"), t("Tower of London", Category.SIGHTS, 38.0, "Book online"), t("West End show", Category.FUN, 70.0, "Day-of tickets can be cheaper"),
            t("Pub meal", Category.FOOD, 18.0, "Fish and chips, pie"), t("Borough Market", Category.FOOD, 12.0, "Food stalls")),
        "de" to listOf(t("Reichstag dome", Category.SIGHTS, 0.0, "Free, register online"), t("Museum Island", Category.CULTURE, 20.0, "Pass for several museums"), t("Neuschwanstein Castle", Category.SIGHTS, 17.0, "Book ahead"),
            t("Currywurst and pretzel", Category.FOOD, 6.0, "Cheap meals"), t("Beer hall evening", Category.FUN, 25.0, "Munich")),
        "tr" to listOf(t("Hagia Sophia", Category.CULTURE, 25.0, "Ticket price for foreign visitors, check the latest rules"), t("Grand Bazaar", Category.SHOPPING, 0.0, "Bargain"), t("Bosphorus ferry", Category.FUN, 2.0, "Public ferry is cheap"),
            t("Hot air balloon", Category.NATURE, 150.0, "Cappadocia, weather dependent"), t("Turkish breakfast", Category.FOOD, 10.0, "Big sharing spread")),
        "id" to listOf(t("Tegallalang rice terraces", Category.NATURE, 2.0, "Small entry fee"), t("Uluwatu temple and Kecak dance", Category.CULTURE, 10.0, "Sunset"), t("Mount Batur sunrise hike", Category.NATURE, 40.0, "With guide"),
            t("Warung meals (local cafes)", Category.FOOD, 3.0, "Nasi goreng, satay"), t("Nusa Penida day trip", Category.FUN, 50.0, "Boat and driver")),
        "my" to listOf(t("Petronas Towers", Category.SIGHTS, 20.0, "Sky bridge ticket. Park outside is free"), t("Batu Caves", Category.CULTURE, 0.0, "Free, modest dress"), t("George Town street art", Category.SIGHTS, 0.0, "Free walk"),
            t("Hawker food", Category.FOOD, 3.0, "Nasi lemak, laksa"), t("Penang Hill", Category.NATURE, 5.0, "Funicular")),
        "us" to listOf(t("Top of the Rock", Category.SIGHTS, 45.0, "City view"), t("Metropolitan Museum", Category.CULTURE, 30.0, "Suggested price. Check current rules"), t("Broadway show", Category.FUN, 130.0, "Discount booths may help"),
            t("Statue of Liberty ferry", Category.SIGHTS, 25.0, "Book ahead"), t("Pizza slice and bagel", Category.FOOD, 5.0, "Cheap classics")),
        "kr" to listOf(t("Gyeongbokgung Palace", Category.CULTURE, 3.0, "Free in hanbok"), t("DMZ tour", Category.CULTURE, 50.0, "Book ahead, bring passport"), t("Korean BBQ", Category.FOOD, 20.0, "Per person"),
            t("N Seoul Tower", Category.SIGHTS, 12.0, "Night view"), t("Gamcheon Culture Village", Category.SIGHTS, 0.0, "Busan, free to walk")),
        "pt" to listOf(t("Pena Palace, Sintra", Category.SIGHTS, 17.0, "Book ahead"), t("Belem Tower", Category.SIGHTS, 8.0, "Small"), t("Fado dinner", Category.CULTURE, 40.0, "Music with food"),
            t("Pasteis de nata", Category.FOOD, 1.5, "Per tart"), t("Port wine cellar tour", Category.FOOD, 15.0, "Porto")),
        "ch" to listOf(t("Lake Lucerne boat ride", Category.NATURE, 30.0, "Cheaper with a rail pass"), t("Gornergrat train, Zermatt", Category.SIGHTS, 90.0, "Matterhorn views, pick a clear day"), t("Jungfrau region trains", Category.NATURE, 70.0, "Costly, one trip is enough"),
            t("Fondue evening", Category.FOOD, 35.0, "Per person"), t("Swiss chocolate tasting", Category.FOOD, 10.0, "Shops or a small tour")),
        "lk" to listOf(t("Temple of the Tooth, Kandy", Category.CULTURE, 12.0, "Modest dress"), t("Sigiriya Rock", Category.SIGHTS, 30.0, "Foreigner ticket, climb early"), t("Ella scenic train", Category.FUN, 5.0, "Book a seat ahead"),
            t("Rice and curry", Category.FOOD, 4.0, "Local meal"), t("Galle Fort walk", Category.SIGHTS, 0.0, "Free to walk")),
        "mv" to listOf(t("House reef snorkelling", Category.NATURE, 0.0, "Often free at the resort"), t("Dolphin cruise", Category.FUN, 55.0, "Sunset boat"), t("Sandbank picnic trip", Category.FUN, 80.0, "Half day"),
            t("Beginner dive", Category.NATURE, 90.0, "With instructor"), t("Spa treatment", Category.FUN, 70.0, "Resort prices")),
        "au" to listOf(t("Sydney Opera House tour", Category.CULTURE, 30.0, "Book ahead"), t("Bondi to Coogee walk", Category.NATURE, 0.0, "Free coastal walk"), t("Whitehaven Beach trip", Category.NATURE, 130.0, "Boat day"),
            t("Great Barrier Reef day", Category.NATURE, 160.0, "Snorkel or dive"), t("Meat pie and flat white", Category.FOOD, 9.0, "Cheap local lunch")),
        "nz" to listOf(t("Milford Sound cruise", Category.NATURE, 85.0, "Book ahead"), t("Skyline gondola, Queenstown", Category.SIGHTS, 40.0, "City and lake view"), t("Jet boat ride", Category.FUN, 90.0, "Optional thrill"),
            t("Gibbston wine tasting", Category.FOOD, 15.0, "Per tasting"), t("Arrowtown walk", Category.CULTURE, 0.0, "Free old gold-rush town")),
        "at" to listOf(t("Schonbrunn Palace", Category.SIGHTS, 28.0, "Book a time slot"), t("Vienna classical concert", Category.CULTURE, 45.0, "Small venues cost less"), t("Hohensalzburg Fortress", Category.SIGHTS, 18.0, "Includes funicular"),
            t("Hallstatt salt mine", Category.CULTURE, 35.0, "With funicular"), t("Coffee house and strudel", Category.FOOD, 9.0, "Sit and relax")),
        "cz" to listOf(t("Prague Castle", Category.SIGHTS, 18.0, "Choose a ticket circuit"), t("Charles Bridge", Category.SIGHTS, 0.0, "Free, go early"), t("Jewish Quarter", Category.CULTURE, 22.0, "Combined ticket"),
            t("Goulash and dumplings", Category.FOOD, 10.0, "Hearty meal"), t("Cesky Krumlov castle", Category.SIGHTS, 12.0, "Day trip")),
        "gr" to listOf(t("Acropolis", Category.SIGHTS, 25.0, "Book a time slot"), t("Acropolis Museum", Category.CULTURE, 17.0, "Quiet after midday"), t("Santorini volcano boat trip", Category.NATURE, 60.0, "Includes hot springs stop"),
            t("Greek salad and souvlaki", Category.FOOD, 12.0, "Tavernas"), t("Oia sunset", Category.SIGHTS, 0.0, "Free, arrive early")),
    )

    // ---------------------------------------------------------------- queries
    const val MIN_DAYS = 1
    const val MAX_DAYS = 14

    fun countries(): List<String> = itineraries.map { it.country }
    fun has(iso: String?) = iso != null && itineraries.any { it.country == iso.lowercase() }
    fun all(): List<Itinerary> = itineraries
    fun thingsToDo(iso: String): List<Thing> = things[iso.lowercase()].orEmpty()

    /** The bundled plan for [iso], cut or extended to [days] days. Null when there is no plan for the country. */
    fun forCountry(iso: String, days: Int): Itinerary? {
        val base = itineraries.firstOrNull { it.country == iso.lowercase() } ?: return null
        val n = days.coerceIn(MIN_DAYS, MAX_DAYS)
        if (n <= base.days.size) return base.copy(days = base.days.take(n))
        val avg = averageCost(base)
        val spare = things[base.country].orEmpty()
        val extra = (base.days.size until n).map { i ->
            val pick = if (spare.isEmpty()) "something you liked" else spare[(i - base.days.size) % spare.size].name
            Day("Day ${i + 1}: free day", "Slow start. Revisit a place you liked.", "Try: $pick.", "Relax and eat somewhere local.", avg)
        }
        return base.copy(days = base.days + extra)
    }

    private fun averageCost(p: Itinerary): Cost {
        val n = p.days.size.coerceAtLeast(1).toDouble()
        val sum = p.days.fold(Cost(0.0, 0.0, 0.0, 0.0)) { a, d -> a + d.cost }
        return Cost(sum.stay / n, sum.food / n, sum.transport / n, sum.activities / n)
    }

    /** Cost for one person for the whole plan. */
    fun perPerson(plan: Itinerary): Cost = plan.days.fold(Cost(0.0, 0.0, 0.0, 0.0)) { a, d -> a + d.cost }

    data class Estimate(val perDayUsd: Double, val totalUsd: Double, val byGroup: Cost, val travellers: Int)

    /**
     * Total for the group. Rooms are shared: from the 2nd traveller on, the stay part counts at 60 percent
     * (a rough rule, because two people share a room and a few more need extra rooms).
     */
    fun totalEstimate(plan: Itinerary, travellers: Int): Estimate {
        val n = travellers.coerceIn(1, 20)
        val one = perPerson(plan)
        val stayFactor = 1.0 + (n - 1) * 0.6
        val group = Cost(one.stay * stayFactor, one.food * n, one.transport * n, one.activities * n)
        val d = plan.days.size.coerceAtLeast(1)
        return Estimate(group.total / d, group.total, group, n)
    }

    /** Converts US dollars to [to] using rates (units per 1 USD). Null when the currency is unknown. */
    fun convert(usd: Double, to: String, rates: Map<String, Double>): Double? {
        if (to.equals("USD", true)) return usd
        return CurrencyLogic.convert(usd, "USD", to, rates.let { if (it.containsKey("USD")) it else it + ("USD" to 1.0) })
    }

    /** Text for the AI "make it fit me" request. Only generic trip facts, nothing personal. */
    fun aiRequest(iso: String, countryName: String, days: Int, travellers: Int, tripType: String, budget: String): String =
        buildString {
            appendLine("Plan a $days-day trip to $countryName for $travellers traveller(s).")
            appendLine("Trip type: $tripType. Budget level: $budget.")
            appendLine("Give a day-by-day plan (morning, afternoon, evening), what to do, rough daily costs in US dollars, and three short tips.")
            append("Keep it short and plain. Say clearly that prices are estimates.")
        }

    val TRIP_TYPES = listOf("Culture", "Food", "Relaxed", "Adventure", "Business and sights")
    val BUDGETS = listOf("Low", "Medium", "High")
}
