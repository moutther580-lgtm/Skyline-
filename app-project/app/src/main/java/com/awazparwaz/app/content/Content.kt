package com.awazparwaz.app.content

/**
 * Original content for Awaz Parwaz, an audio-first flight simulator
 * designed for blind players. All lesson text, missions, and cue
 * descriptions in this file are written for this app.
 */

data class Lesson(
    val title: String,
    val body: String
)

val lessons: List<Lesson> = listOf(
    Lesson(
        title = "1. Hearing Your Aircraft",
        body = "Forget the screen for a minute. In this cockpit the engine is your power gauge: idle is a low, lazy rumble, and as you open the throttle the note climbs and hardens. Wind is your speedometer. It whispers on the taxiway, talks during the takeoff roll, and shouts if you dive. When you are not sure where you stand, single tap. The co-pilot reads speed, altitude and heading, in that order, every time. Missed it? Triple tap repeats the last announcement word for word. And if speech is stepping on a sound you need, two-finger tap shuts the voice up without touching the flight."
    ),
    Lesson(
        title = "2. Pitch and Bank: Nose and Wings",
        body = "Pitch is simply where the nose points. Swipe down with one finger and the nose comes up, the way pulling a stick toward your chest lifts a real aircraft. Swipe up to push the nose down. Turning is different: aircraft turn by banking, tilting the wings, so one-finger swipe left or right banks you into a 10-degree turn and the co-pilot calls the new heading. Three swipes, 30 degrees. Count them out loud if it helps; plenty of pilots do. Small inputs, then listen. The most common beginner mistake is swiping five times, hearing nothing change instantly, and swiping five more."
    ),
    Lesson(
        title = "3. Speed and Altitude",
        body = "Speed and altitude trade against each other like money between two pockets. Nose up spends speed to buy height. Nose down cashes height back into speed. Throttle is the only way to add to both: two fingers swipe up for more power, down for less. The dangerous corner is slow with the nose high. The wing stops flying, the stall warning sounds, and the fix is always the same order: nose down first with a one-finger swipe up, then throttle. Pulling up harder makes a stall worse, in this game and in a real Cessna."
    ),
    Lesson(
        title = "4. Takeoff",
        body = "Take Faisalabad to Lahore as your first hop; it is short, flat and forgiving. At the gate, finish the checklist, then in the cockpit wait for the tower. Double tap answers and confirms. Brakes come off with a three-finger double tap. Now two fingers swipe up and listen: engine rising, runway joints ticking faster under the tyres, wind building. When the co-pilot calls rotation speed, one gentle swipe down lifts the nose. Do not yank. Once the rumble stops and you are climbing, two-finger double tap brings the gear up, and flaps come up in stages as speed grows. If the roll feels wrong before rotation, throttle back and brake. Rejecting a takeoff is a pilot decision, not a failure."
    ),
    Lesson(
        title = "5. Cruise and Autopilot",
        body = "Cruise is mostly leaving the aircraft alone. Check in with a single tap now and then, correct heading in single 10-degree swipes, and let the engine and wind settle into one steady sound. When things are stable, three fingers swipe up engages the autopilot; listen for the chime and the spoken confirmation, because a swipe that did not register sounds exactly like nothing. While it flies, three-finger tap opens the radio, swipe right asks the cabin, swipe left or down asks navigation and distance to destination. Each answer is spoken once and your gestures keep working. Prefer buttons? Buttons mode keeps TalkBack on and labels every control; it is the same aircraft, just a different way in."
    ),
    Lesson(
        title = "6. Approach and Descent Checks",
        body = "Most bad landings are decided five minutes early, on a rushed approach. Slow down before you descend: throttle back, flaps down in stages with two-finger swipe right, gear down with a two-finger double tap, and wait for the clunk that says the gear locked. Single tap often. You are listening for three numbers behaving: speed steady, altitude falling gently, heading on the runway line. Three-finger swipe left gives distance to destination, which tells you whether your descent is early or late. Too high, too fast, or just not settled? Add power, nose up, climb away and come back. A go-around costs a few minutes. Forcing a bad approach costs the aircraft."
    ),
    Lesson(
        title = "7. Landing",
        body = "A good landing is boring, and boring is the compliment. Cross the runway threshold slow and steady, flaps and gear down, nose slightly up. Ease the throttle back and let the aircraft settle; you will hear the wind soften, then the touchdown thump, then runway rumble again under the tyres. That sequence is your confirmation. Brakes with a three-finger double tap, small left and right swipes to stay straight, and slow right down before you turn off. Passengers applaud a smooth one. The flight report scores the touchdown and names mistakes plainly, so read it even when the landing felt fine; that is where the learning is."
    ),
    Lesson(
        title = "8. Emergencies",
        body = "Warnings are information, not punishment. Stall warning: nose down, then power. Overspeed: throttle back and level the nose before the airframe complains louder. Terrain warning: power and climb, now, questions later. In rain and thunder, slow down, keep the wings level, and believe the co-pilot's numbers over the noise. Two habits save more flights than any reflex. First, single tap before you act, so you fix the problem you actually have. Second, when you are unsure, hold one finger down and ask what to do now; the co-pilot gives the next safe step. Need thinking time? Two-finger hold pauses the flight. Use it. Nobody is timing your dignity."
    )
)


/**
 * The complete gesture guide, as (gesture, action) pairs.
 * These are the only flight gestures in the app.
 */
val gestureGuide: List<Pair<String, String>> = listOf(
    "One finger swipe down" to "Nose up: raise the nose and climb",
    "One finger swipe up" to "Nose down: lower the nose and descend",
    "One finger swipe left or right" to "Turn 10 degrees in that direction. Repeat the swipe for a bigger turn",
    "Two fingers swipe up or down" to "Throttle: swipe up for more power, down for less",
    "Two fingers swipe left or right" to "Flaps: swipe right to lower flaps, left to raise them",
    "Two-finger double tap" to "Landing gear up or down",
    "Three-finger double tap" to "Brakes on or off",
    "Single tap" to "Hear speed, altitude, and heading",
    "Double tap" to "Confirm, or answer the tower",
    "Triple tap" to "Repeat the last announcement",
    "One finger hold" to "Ask: what should I do now?",
    "Two finger tap" to "Silence speech",
    "Two finger hold for 2 seconds" to "Pause the flight, or resume it if already paused. Keep fingers down until it speaks",
    "Three finger tap" to "Open the radio",
    "Three fingers swipe up" to "Autopilot on or off",
    "Three fingers swipe right" to "Hear the cabin report",
    "Three fingers swipe left or down" to "Hear the navigation status and distance to destination",
    "Buttons mode" to
        "The cockpit starts in buttons mode with TalkBack on. Every gesture also has a labelled button there. Choose Use gestures, black screen, then suspend TalkBack"
)

data class SoundCue(
    val name: String,
    val meaning: String,
    val fileName: String
)

/**
 * Every sound the game needs, with the file name each recording
 * should be saved under in the app's sound assets.
 */
val soundCues: List<SoundCue> = listOf(
    SoundCue("Engine Start", "The engine cranking and catching as it starts", "engine_start.ogg"),
    SoundCue("Engine Idle", "Low, steady engine rumble on the ground", "engine_idle.ogg"),
    SoundCue("Engine Takeoff Power", "Full-throttle engine roar during the takeoff roll", "engine_takeoff.ogg"),
    SoundCue("Engine Cruise", "Settled engine hum at cruise power", "engine_cruise.ogg"),
    SoundCue("Wind Rush", "Air flowing past the fuselage; louder means faster", "wind_rush.ogg"),
    SoundCue("Stall Warning", "Urgent warning that the wing is about to stall", "stall_warning.ogg"),
    SoundCue("Gear Moving", "Hydraulic whine while the landing gear travels", "gear_moving.ogg"),
    SoundCue("Gear Locked", "Solid clunk when the gear locks up or down", "gear_locked.ogg"),
    SoundCue("Flaps Moving", "Motor hum while the flaps extend or retract", "flaps_moving.ogg"),
    SoundCue("Touchdown", "Thump of the wheels meeting the runway", "touchdown.ogg"),
    SoundCue("Brakes", "Brake squeal and rumble while slowing on the ground", "brakes_taxi.ogg"),
    SoundCue("Reverse Thrust", "Engine roar reversed to help stop after landing", "reverse_thrust.ogg"),
    SoundCue("Radio Click", "Click and static burst when the radio opens or closes", "radio_click.ogg"),
    SoundCue("Cabin Chime", "Soft two-tone chime for cabin announcements", "cabin_chime.ogg"),
    SoundCue("Success", "Bright confirmation jingle for a job well done", "success.ogg"),
    SoundCue("Failure", "Low descending tone when something goes wrong", "failure.ogg"),
    SoundCue("Button Tap", "Short click confirming a menu selection", "button_tap.ogg"),
    SoundCue("Airport Ambience", "Distant aircraft, vehicles, and terminal sounds at the gate", "airport_ambience.ogg"),
    SoundCue("Rain", "Rain drumming on the fuselage and windows", "rain.ogg"),
    SoundCue("Thunder", "Rolling thunder during stormy weather", "thunder.ogg"),
    SoundCue("Autopilot On", "Two-tone chime when the autopilot engages", "seatbelt_chime.ogg"),
    SoundCue("Autopilot Off", "Disconnect warning when the autopilot disengages", "autopilot_disconnect.ogg"),
    SoundCue("Altitude Callout 1000", "Attention chime; the co-pilot speaks the altitude, passing one thousand feet on approach", "master_caution.ogg"),
    SoundCue("Altitude Callout 500", "Attention chime; the co-pilot speaks the altitude, passing five hundred feet on approach", "master_caution.ogg"),
    SoundCue("Altitude Callout 100", "Attention chime; the co-pilot speaks the altitude, passing one hundred feet before touchdown", "master_caution.ogg"),
    SoundCue("Overspeed Warning", "Warning clacker when flying faster than the safe limit", "overspeed_warning.ogg"),
    SoundCue("Terrain Warning", "Urgent pull-up warning when the ground is too close", "terrain_warning.ogg"),
    SoundCue("Master Caution", "Attention chime for a system problem that needs checking", "master_caution.ogg"),
    SoundCue("ILS Beacon Tone", "Guidance tone that steadies when aligned with the runway", "ils_beacon.ogg"),
    SoundCue("Turn Tick", "Soft switch click for each 10 degrees of heading change", "switch_click.ogg"),
    SoundCue("Turbulence Rattle", "Cabin rattling and shaking in rough air", "turbulence_rattle.ogg"),
    SoundCue("Checklist Complete", "Confirmation chime when a checklist is finished", "success_chime.ogg"),
    SoundCue("Airport Announcement Chime", "Two soft notes before a terminal announcement. In the intro it plays once, then the airport ambience starts.", "airport_announcement_chime.ogg"),
    SoundCue("Passenger Applause", "Short clapping from the cabin after a smooth touchdown. A hard landing does not earn it.", "applause_passengers.ogg"),
    SoundCue("APU Start", "The small auxiliary power unit winding up at the gate, before the main engines.", "apu_start.ogg"),
    SoundCue("ATC Radio", "Tower radio texture: a click, a breath of static, then the controller's voice.", "atc_radio.ogg"),
    SoundCue("Autopilot Disconnect", "The warning tone when the autopilot lets go and the aircraft is yours again.", "autopilot_disconnect.ogg"),
    SoundCue("Baggage Cart", "A loaded cart rattling past on the apron while you sit at the gate.", "baggage_cart.ogg"),
    SoundCue("Birds at the Airport", "Morning birds near the fence at a quiet airfield. Scenery only, no action needed.", "birds_airport.ogg"),
    SoundCue("Passengers Boarding", "Footsteps, seat belts and low voices while passengers find their seats.", "boarding_passengers.ogg"),
    SoundCue("Brakes While Taxiing", "Brake squeal and tyre rumble as you slow down on the taxiway.", "brakes_taxi.ogg"),
    SoundCue("Menu Button Click", "The short click under menu buttons, so a tap never feels silent.", "button_click_ui.ogg"),
    SoundCue("Cabin Ambience", "Air-conditioning hiss and muffled cabin sounds during cruise.", "cabin_ambience.ogg"),
    SoundCue("Cabin Door Closing", "The heavy thud and seal of the cabin door before pushback.", "cabin_door_close.ogg"),
    SoundCue("City Below", "Distant traffic heard low over a city on departure or approach.", "city_ambience.ogg"),
    SoundCue("Cockpit Alarm", "A repeating alarm for a serious problem. Single tap, hear the status, then act.", "cockpit_alarm.ogg"),
    SoundCue("Coin Reward", "Coins paid after a parked landing or a finished mission.", "coin_reward.ogg"),
    SoundCue("Compass Beep", "A short beep marking a heading change, so turns can be counted by ear.", "compass_beep.ogg"),
    SoundCue("Crash Impact", "The impact sound when a flight ends badly. The report explains what went wrong.", "crash_impact.ogg"),
    SoundCue("Desert Wind", "Dry wind over open ground, heard on routes like Karachi to Dubai.", "desert_wind.ogg"),
    SoundCue("Emergency Siren", "Airport emergency vehicles, only in emergency situations.", "emergency_siren.ogg"),
    SoundCue("Failure Buzz", "A low buzz when an action cannot be done, for example not enough coins.", "failure_buzz.ogg"),
    SoundCue("Fire Alarm", "Fire warning. Treat it as urgent: slow down, descend, and land.", "fire_alarm.ogg"),
    SoundCue("Flaps Moving (Short)", "The short motor sound for one stage of flaps.", "flaps.ogg"),
    SoundCue("Fuel Truck", "The fuel truck arriving and coupling up at the gate.", "fuel_truck.ogg"),
    SoundCue("Gear Going Down", "Hydraulics and wind noise as the landing gear lowers. Wait for the locked clunk.", "gear_down.ogg"),
    SoundCue("Gear Going Up", "The gear folding away after takeoff. The rumble fades as the doors close.", "gear_up.ogg"),
    SoundCue("GPWS Warning", "Ground proximity warning: the ground is too close. Pull up and add power.", "gpws_warning.ogg"),
    SoundCue("Hail", "Hail hammering the fuselage in a storm cell. Slow down and leave the weather.", "hail.ogg"),
    SoundCue("Jet Engine at Cruise", "The settled jet hum at cruise power, higher and smoother than the trainer.", "jet_engine_cruise.ogg"),
    SoundCue("Jet Engine at Idle", "A jet idling at the gate, mostly fan whine and moving air.", "jet_engine_idle.ogg"),
    SoundCue("Jet Engine Starting", "The slow spool-up whine as a jet engine catches and stabilises.", "jet_engine_start.ogg"),
    SoundCue("Touchdown (Firm)", "A firmer touchdown thump. Compare it with the soft one to judge your landing.", "landing_touchdown.ogg"),
    SoundCue("Rank Up", "Played when your XP crosses into a new rank, after the flight report.", "level_up.ogg"),
    SoundCue("Lightning Crack", "A sharp crack close by in a thunderstorm.", "lightning.ogg"),
    SoundCue("Mountain Wind", "Wind working over high ground, heard on northern routes.", "mountain_wind.ogg"),
    SoundCue("Ocean Coast", "Surf and open water below on coastal approaches, for example into Karachi.", "ocean_coast.ogg"),
    SoundCue("Propeller Engine Loop", "The steady propeller beat of the trainer in cruise.", "propeller_engine_loop.ogg"),
    SoundCue("Propeller Engine Starting", "The trainer's propeller turning over and catching, blade by blade.", "propeller_engine_start.ogg"),
    SoundCue("Radio Static", "Static between transmissions. If you hear only this, the tower has not answered yet.", "radio_static.ogg"),
    SoundCue("Rain on the Aircraft", "Rain drumming on the skin of the aircraft, louder as speed builds.", "rain_on_aircraft.ogg"),
    SoundCue("Seat Belt Chime", "The cabin chime for the seat belt sign. It also confirms autopilot engaging.", "seatbelt_chime.ogg"),
    SoundCue("Water Splash", "Water spray on a wet runway during the landing roll.", "splash_water.ogg"),
    SoundCue("Spoilers and Airbrake", "The rumble of spoilers dumping lift after touchdown, helping the brakes.", "spoilers_airbrake.ogg"),
    SoundCue("Checklist Chime", "A clean chime when the last checklist item is done and the flight can start.", "success_chime.ogg"),
    SoundCue("Switch Click", "A cockpit switch being thrown: throttle steps, pitch and turn confirmations.", "switch_click.ogg"),
    SoundCue("Takeoff Roll", "Tyres and runway joints speeding up under you before rotation.", "takeoff_roll.ogg"),
    SoundCue("Taxi Power", "Low engine power for moving on the ground, below takeoff power.", "taxi_engine.ogg"),
    SoundCue("Throttle to Takeoff Power", "Levers pushed forward and engines answering for departure.", "throttle_takeoff.ogg"),
    SoundCue("Thunderstorm", "A full storm: rain, wind and thunder together. Best avoided, not flown through.", "thunderstorm.ogg"),
    SoundCue("Cockpit Wind", "Wind over the nose. It grows with speed, so it works as a rough speedometer.", "wind_cockpit.ogg")
)

data class Mission(
    val title: String,
    val fromCode: String,
    val toCode: String,
    val rewardCoins: Int,
    val difficulty: String,
    /** One-line briefing the pilot hears before accepting the job. */
    val briefing: String
)

val missions: List<Mission> = listOf(
    Mission("First Solo Hop", "LHE", "ISB", 100, "Easy",
        "Lahore to Islamabad. Short, flat, and the right place to learn the landing."),
    Mission("Capital Return", "ISB", "LHE", 120, "Easy",
        "Bring the aircraft home to Lahore. Same route, opposite direction, different wind."),
    Mission("Coast Bound", "LHE", "KHI", 180, "Easy",
        "Lahore down to Karachi. Listen for the coast on approach; the sea changes the sound."),
    Mission("Northern Run", "KHI", "ISB", 220, "Medium",
        "Karachi to Islamabad, a longer climb with weather possible over the plains."),
    Mission("Mountain Approach", "ISB", "PEW", 260, "Medium",
        "Islamabad to Peshawar. High ground nearby, so mind your altitude on the way in."),
    Mission("Desert Crossing", "KHI", "DXB", 350, "Medium",
        "Karachi across the water and desert to Dubai. Long cruise; use the autopilot."),
    Mission("Gulf Shuttle", "LHE", "DOH", 420, "Medium",
        "Lahore to Doha, the route half the country knows by heart. Earn it by ear."),
    Mission("Night Over the Sea", "KHI", "SIN", 550, "Hard",
        "Karachi to Singapore over open water. No landmarks, just numbers and patience."),
    Mission("Long Haul West", "ISB", "IST", 700, "Hard",
        "Islamabad to Istanbul. Fuel, weather and a long descent into a busy airport."),
    Mission("Captain's Atlantic", "LHE", "LHR", 1000, "Expert",
        "Lahore to London. The full job: long haul, jet speeds, and a landing that counts.")
)

data class CareerRank(
    val title: String,
    val xpRequired: Int
)

/**
 * Career ladder from first lessons to the left seat,
 * with the total XP needed to reach each rank.
 */
val careerRanks: List<CareerRank> = listOf(
    CareerRank("Student", 0),
    CareerRank("Trainee Pilot", 100),
    CareerRank("Private Pilot", 300),
    CareerRank("Commercial Pilot", 700),
    CareerRank("First Officer", 1500),
    CareerRank("Captain", 3000),
    CareerRank("Senior Captain", 6000)
)
