package com.awazparwaz.app.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Awaz Parwaz simulation core.
 *
 * Original, deliberately simple flight model for an audio-first flight
 * simulator. Pure Kotlin: no platform, UI, audio, file or network code.
 * The caller advances time with [SimEngine.tick] and speaks / displays
 * the returned event strings.
 */

private fun routeFuelKg(
    originLat: Double,
    originLon: Double,
    destLat: Double,
    destLon: Double,
    aircraft: AircraftType
): Double {
    val dLat = (destLat - originLat) * PI / 180.0
    val dLon = (destLon - originLon) * PI / 180.0
    val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
        cos(originLat * PI / 180.0) * cos(destLat * PI / 180.0) *
        sin(dLon / 2.0) * sin(dLon / 2.0)
    val distanceKm = 2.0 * 6371.0 * asin(min(1.0, sqrt(a)))
    val cruiseKt = aircraft.maxSpeedKt * 0.85
    val cruiseHours = distanceKm / (cruiseKt * 1.852)
    // Burn factor at cruise throttle, matching burnFuel's 0.15 + 0.85 * throttle.
    val cruiseBurnKg = aircraft.fuelBurnKgPerHour * (0.15 + 0.85 * 0.85) * cruiseHours
    return max(aircraft.fuelBurnKgPerHour, cruiseBurnKg * 1.35)
}

/** Exterior / cabin lights a pilot switches through a flight. Original system. */
enum class AircraftLight(val label: String, val purpose: String) {
    NAVIGATION("Navigation lights", "red left, green right, white tail; on whenever the aircraft is powered"),
    BEACON("Beacon light", "red anti-collision beacon; on before engine start, off after shutdown"),
    STROBE("Strobe lights", "white wingtip strobes; on entering the runway and in the air"),
    TAXI("Taxi light", "nose light for taxiing on the ground"),
    LANDING("Landing lights", "bright wing lights for takeoff, approach and landing"),
    LOGO("Logo light", "lights the tail logo at night"),
    WING("Wing lights", "inspection lights over the wings"),
    CABIN_SIGNS("Cabin signs", "seat belt and no smoking signs for passengers")
}

/** Tower / ATC conversation stages, in the order a real flight hears them. */
enum class AtcStage {
    PUSHBACK, TAXI, LINE_UP, TAKEOFF, DEPARTURE, CRUISE,
    DESCENT, APPROACH, LANDING, VACATE, PARKED, EMERGENCY
}

enum class FlightPhase {
    GATE,
    TAXI,
    TAKEOFF,
    CLIMB,
    CRUISE,
    DESCENT,
    APPROACH,
    LANDING,
    ROLLOUT,
    PARKED,
    CRASHED
}

/**
 * @property maxSpeedKt maximum safe speed in knots
 * @property cruiseAltFt typical cruise altitude in feet
 * @property fuelBurnKgPerHour fuel burn at full throttle, kg per hour
 * @property priceCoins in-game unlock price
 */
data class AircraftType(
    val name: String,
    val maxSpeedKt: Double,
    val cruiseAltFt: Int,
    val fuelBurnKgPerHour: Double,
    val priceCoins: Int,
    val description: String
)

/** The four aircraft available in Awaz Parwaz, smallest first. */
val aircraftTypes: List<AircraftType> = listOf(
    AircraftType(
        name = "Trainer",
        maxSpeedKt = 160.0,
        cruiseAltFt = 8000,
        fuelBurnKgPerHour = 45.0,
        priceCoins = 0,
        description = "The school aircraft. Slow, forgiving, and honest: it warns you well before it bites. Learn takeoff, turns and landing here."
    ),
    AircraftType(
        name = "Turboprop",
        maxSpeedKt = 280.0,
        cruiseAltFt = 20000,
        fuelBurnKgPerHour = 450.0,
        priceCoins = 1500,
        description = "Propellers, regional routes, real airline work. Faster and higher than the trainer, still gentle coming down."
    ),
    AircraftType(
        name = "Regional Jet",
        maxSpeedKt = 430.0,
        cruiseAltFt = 33000,
        fuelBurnKgPerHour = 1400.0,
        priceCoins = 5000,
        description = "A proper jet for city-to-city work. Everything happens sooner, so plan the descent early."
    ),
    AircraftType(
        name = "Airliner",
        maxSpeedKt = 490.0,
        cruiseAltFt = 38000,
        fuelBurnKgPerHour = 2600.0,
        priceCoins = 12000,
        description = "The big one. Fastest, highest, heaviest, and the least forgiving of a rushed approach. Earn it."
    )
)

/** Mutable snapshot of one flight. All values are plain numbers. */
class FlightState(
    var lat: Double = 0.0,
    var lon: Double = 0.0,
    var altitudeFt: Double = 0.0,
    var speedKt: Double = 0.0,
    var headingDeg: Double = 0.0,
    var verticalSpeedFpm: Double = 0.0,
    /** 0.0 = idle, 1.0 = full power. */
    var throttle: Double = 0.0,
    /** Positive = nose up. */
    var pitchDeg: Double = 0.0,
    /** Positive = banked right, negative = banked left. */
    var bankDeg: Double = 0.0,
    var gearDown: Boolean = true,
    /** 0 = clean, 3 = full flaps. */
    var flaps: Int = 0,
    var brakes: Boolean = false,
    var fuelKg: Double = 0.0,
    var phase: FlightPhase = FlightPhase.GATE,
    var autopilot: Boolean = false,
    var elapsedSec: Double = 0.0,
    // Engine / APU systems. Engines start running so a first flight is
    // never trapped; the pilot can shut down and restart on the ground.
    var enginesOn: Boolean = true,
    var apuOn: Boolean = false,
    /** 0 = stopped, 1 = fully spooled at commanded throttle. */
    var engineSpool: Double = 0.25,
    // Flight feeling: what the seat of the pants would tell a pilot.
    /** 0 calm .. 1 severe. */
    var turbulence: Double = 0.0,
    var gForce: Double = 1.0,
    /** Stall / high-speed buffet shaking, 0..1. */
    var buffet: Double = 0.0,
    var spoilersDeployed: Boolean = false,
    var reverseThrust: Boolean = false,
    var transponderCode: Int = 2000
) {
    /** Lights currently on. Navigation + beacon start on, as powered. */
    val lightsOn: MutableSet<AircraftLight> =
        mutableSetOf(AircraftLight.NAVIGATION, AircraftLight.BEACON, AircraftLight.CABIN_SIGNS)
}

/**
 * One flight from origin to destination in [aircraft].
 *
 * Call [tick] regularly (for example every 0.1-1.0 seconds of game time).
 * It returns short event / warning strings for this step only, such as
 * "Stall warning", "Gear down" phase changes, touchdown and crash events.
 * Warnings are throttled so they do not repeat on every tick.
 */
class SimEngine(
    val originLat: Double,
    val originLon: Double,
    val destLat: Double,
    val destLon: Double,
    val aircraft: AircraftType
) {
    val state: FlightState = FlightState(
        lat = originLat,
        lon = originLon,
        altitudeFt = 0.0,
        speedKt = 0.0,
        headingDeg = 0.0,
        // Fuel for this route at cruise power plus a 35 percent reserve,
        // at least one hour at full-throttle burn. A fixed tank made long
        // career routes impossible in every aircraft: the tank ran dry
        // hours before the destination no matter how well the pilot flew.
        // Circling, detours and full-throttle flying still burn the reserve.
        fuelKg = routeFuelKg(originLat, originLon, destLat, destLon, aircraft),
        phase = FlightPhase.GATE
    )

    /** Human-readable mistakes made during this flight, in order. */
    val mistakes: MutableList<String> = mutableListOf()

    private var hasBeenAirborne: Boolean = false
    private var touchdownVerticalSpeedFpm: Double = 0.0
    private var touchdownSpeedKt: Double = 0.0
    private var touchdownStallSpeedKt: Double = 0.0
    private var landed: Boolean = false

    /** Distance to the destination at touchdown, or null before touchdown. */
    var touchdownDistanceKm: Double? = null
        private set

    /**
     * True only after a touchdown within [maxKm] of the destination.
     * Career income and mission rewards must use this, not PARKED alone:
     * a gentle landing far from the destination is still a landing,
     * but it did not complete the route.
     */
    fun landedAtDestination(maxKm: Double = 10.0): Boolean {
        if (!landed || !maxKm.isFinite() || maxKm < 0.0) return false
        val distance = touchdownDistanceKm ?: return false
        return distance <= maxKm
    }

    // Episode flags, so one continuous stall / overspeed is one mistake.
    private var stallActive: Boolean = false
    private var overspeedActive: Boolean = false
    private var lowFuelWarned: Boolean = false
    private var emptyFuelWarned: Boolean = false

    private val lastWarningAtSec: MutableMap<String, Double> = mutableMapOf()

    // ATC conversation state.
    var atcStage: AtcStage = AtcStage.PUSHBACK
        private set
    private var atcReadBack: Boolean = false
    private var lastAtcAnnounced: AtcStage? = null
    /** Deterministic squawk so a flight keeps one code start to finish. */
    val squawkCode: Int = 2000 + ((abs(originLat * 37.0 + destLon * 91.0).toInt()) % 4000)
    private var lastTurbulenceBand: Int = 0
    private var rotateCalled: Boolean = false
    private var positiveClimbCalled: Boolean = false
    private val altitudeCalloutsDone: MutableSet<Int> = mutableSetOf()
    private var lastGroundBumpAtSec: Double = -99.0

    init {
        state.headingDeg = bearingToDest()
        state.transponderCode = squawkCode
    }

    /** Speed below which this aircraft stalls, in knots. */
    fun stallSpeedKt(): Double {
        // Flaps lower the stall speed a little.
        val base = (aircraft.maxSpeedKt * 0.22).coerceIn(45.0, 140.0)
        return base * (1.0 - state.flaps * 0.05)
    }

    // ------------------------------------------------------------------
    // Controls
    // ------------------------------------------------------------------

    fun setThrottle(value: Double) {
        if (!value.isFinite()) return
        state.throttle = value.coerceIn(0.0, 1.0)
    }

    fun pitchUp(stepDeg: Double = 2.0) {
        if (!stepDeg.isFinite()) return
        state.pitchDeg = (state.pitchDeg + abs(stepDeg)).coerceIn(-20.0, 25.0)
    }

    fun pitchDown(stepDeg: Double = 2.0) {
        if (!stepDeg.isFinite()) return
        state.pitchDeg = (state.pitchDeg - abs(stepDeg)).coerceIn(-20.0, 25.0)
    }

    /** Turn left now and bank left briefly; the bank then eases back. */
    fun turnLeft(deg: Double = 5.0) {
        if (!deg.isFinite()) return
        val amount = abs(deg)
        state.headingDeg = normalizeHeading(state.headingDeg - amount)
        state.bankDeg = (-amount * 2.0).coerceIn(-30.0, 0.0)
    }

    /** Turn right now and bank right briefly; the bank then eases back. */
    fun turnRight(deg: Double = 5.0) {
        if (!deg.isFinite()) return
        val amount = abs(deg)
        state.headingDeg = normalizeHeading(state.headingDeg + amount)
        state.bankDeg = (amount * 2.0).coerceIn(0.0, 30.0)
    }

    /** Returns the new gear state: true = down. Gear stays down on ground. */
    fun toggleGear(): Boolean {
        if (state.altitudeFt <= 0.0 && state.gearDown) {
            return true
        }
        state.gearDown = !state.gearDown
        return state.gearDown
    }

    /** Raise flaps one notch. Returns the new flap setting, 0..3. */
    fun flapsUp(): Int {
        state.flaps = (state.flaps - 1).coerceIn(0, 3)
        return state.flaps
    }

    /** Lower flaps one notch. Returns the new flap setting, 0..3. */
    fun flapsDown(): Int {
        state.flaps = (state.flaps + 1).coerceIn(0, 3)
        return state.flaps
    }

    /** Returns the new brake state: true = brakes on. */
    fun toggleBrakes(): Boolean {
        state.brakes = !state.brakes
        return state.brakes
    }

    /** Returns the new autopilot state: true = autopilot flying. */
    fun toggleAutopilot(): Boolean {
        state.autopilot = !state.autopilot
        if (state.autopilot) {
            state.brakes = false
        }
        return state.autopilot
    }

    // ------------------------------------------------------------------
    // Lights, engines, APU
    // ------------------------------------------------------------------

    fun isLightOn(light: AircraftLight): Boolean = light in state.lightsOn

    /** Toggle one light; returns its new state. */
    fun toggleLight(light: AircraftLight): Boolean {
        return if (light in state.lightsOn) { state.lightsOn.remove(light); false }
        else { state.lightsOn.add(light); true }
    }

    fun setLight(light: AircraftLight, on: Boolean) {
        if (on) state.lightsOn.add(light) else state.lightsOn.remove(light)
    }

    /** Spoken lights checklist: what is on, and what this phase wants. */
    fun lightsStatus(): String {
        val on = AircraftLight.values().filter { it in state.lightsOn }
            .joinToString(", ") { it.label }
        val wanted = wantedLights()
        val missing = wanted.filter { it !in state.lightsOn }
        return "Lights on: " + (if (on.isEmpty()) "none" else on) + ". " +
            if (missing.isEmpty()) "Correct for this phase."
            else "For this phase also switch on: " +
                missing.joinToString(", ") { it.label } + "."
    }

    /** Lights this phase of flight calls for. */
    fun wantedLights(): List<AircraftLight> = when (state.phase) {
        FlightPhase.GATE -> listOf(AircraftLight.NAVIGATION, AircraftLight.BEACON, AircraftLight.CABIN_SIGNS)
        FlightPhase.TAXI -> listOf(AircraftLight.NAVIGATION, AircraftLight.BEACON, AircraftLight.TAXI, AircraftLight.CABIN_SIGNS)
        FlightPhase.TAKEOFF, FlightPhase.CLIMB, FlightPhase.APPROACH, FlightPhase.LANDING ->
            listOf(AircraftLight.NAVIGATION, AircraftLight.BEACON, AircraftLight.STROBE, AircraftLight.LANDING, AircraftLight.CABIN_SIGNS)
        FlightPhase.CRUISE, FlightPhase.DESCENT ->
            listOf(AircraftLight.NAVIGATION, AircraftLight.BEACON, AircraftLight.STROBE)
        FlightPhase.ROLLOUT -> listOf(AircraftLight.NAVIGATION, AircraftLight.BEACON, AircraftLight.TAXI, AircraftLight.CABIN_SIGNS)
        FlightPhase.PARKED -> listOf(AircraftLight.NAVIGATION)
        FlightPhase.CRASHED -> emptyList()
    }

    /** One switch sets every light this phase wants (assisted mode). */
    fun setLightsForPhase(): String {
        wantedLights().forEach { state.lightsOn.add(it) }
        if (state.phase == FlightPhase.CRUISE || state.phase == FlightPhase.DESCENT) {
            state.lightsOn.remove(AircraftLight.LANDING)
            state.lightsOn.remove(AircraftLight.TAXI)
        }
        return lightsStatus()
    }

    /**
     * Start or shut down the engines. Ground only, throttle idle for
     * shutdown; beacon must be on to start, like a real ramp.
     * Returns a spoken result.
     */
    fun toggleEngines(): String {
        if (state.altitudeFt > 0.0) return "Engines cannot be shut down in the air."
        if (state.enginesOn) {
            if (state.throttle > 0.1) return "Throttle to idle before shutdown."
            if (state.speedKt > 5.0) return "Stop the aircraft before shutdown."
            state.enginesOn = false
            state.throttle = 0.0
            return "Engines shut down. Beacon can go off. APU " +
                if (state.apuOn) "is running for power." else "is off."
        }
        if (AircraftLight.BEACON !in state.lightsOn) {
            return "Beacon light first, then engine start."
        }
        if (state.fuelKg <= 0.0) return "No fuel. Engines will not start."
        state.enginesOn = true
        return "Engines starting. Watch the spool rise, then taxi light on."
    }

    fun toggleApu(): String {
        state.apuOn = !state.apuOn
        return if (state.apuOn) "APU running. Cabin power and air are on."
        else "APU off."
    }

    /** Engine gauges as speech: N1/RPM, exhaust temperature, oil. */
    fun engineGauges(): String {
        val jet = aircraft.name.contains("Jet") || aircraft.name == "Airliner"
        val spoolPct = (state.engineSpool * 100.0).toInt()
        val egt = if (state.enginesOn) 420 + (state.engineSpool * 380.0).toInt() else 40
        val oil = if (state.enginesOn) 55 + (state.engineSpool * 35.0).toInt() else 0
        return if (!state.enginesOn) {
            "Engines off. " + if (state.apuOn) "APU running." else "APU off."
        } else {
            (if (jet) "N1 " else "Propeller RPM ") + spoolPct + " percent. " +
                "Exhaust temperature " + egt + " degrees. Oil pressure " + oil + " percent. " +
                "Fuel " + state.fuelKg.toInt() + " kilograms. " +
                if (state.apuOn) "APU also running." else "APU off."
        }
    }

    // ------------------------------------------------------------------
    // Tower / ATC
    // ------------------------------------------------------------------

    /** Runway designator from the current heading, e.g. runway 09. */
    fun runwayInUse(): String {
        val rwy = ((state.headingDeg / 10.0).toInt() % 36).let { if (it == 0) 36 else it }
        return "runway " + rwy.toString().padStart(2, '0')
    }

    /** A plausible tower frequency that stays fixed for the flight. */
    fun towerFrequency(): String {
        val base = 118.0 + (squawkCode % 180) / 10.0
        return String.format(java.util.Locale.US, "%.2f", base)
    }

    /**
     * Current tower instruction. Asking again repeats it; it only moves
     * on when the flight reaches the next stage (see tick) or the pilot
     * reads it back after the stage has been reached.
     */
    fun atcInstruction(): String {
        val call = "Tower: Awaz Parwaz, "
        val wind = "Wind " + ((squawkCode % 36) * 10).toString().padStart(3, '0') +
            " degrees, " + (4 + squawkCode % 9) + " knots."
        return when (atcStage) {
            AtcStage.PUSHBACK -> call + "pushback and start approved. Squawk " +
                squawkCode + ". " + wind + " Read back, then taxi light on."
            AtcStage.TAXI -> call + "taxi to " + runwayInUse() +
                " via the main taxiway. Hold short of the runway."
            AtcStage.LINE_UP -> call + "line up and wait, " + runwayInUse() +
                ". Strobe and landing lights on."
            AtcStage.TAKEOFF -> call + "cleared for takeoff, " + runwayInUse() + ". " + wind
            AtcStage.DEPARTURE -> call + "radar contact. Climb to cruise, " +
                "contact departure on " + towerFrequency() + "."
            AtcStage.CRUISE -> call + "maintain cruise. Report ready for descent. " +
                "Traffic is clear on your route."
            AtcStage.DESCENT -> call + "descend now, expect vectors for the approach. " +
                "Cabin signs on."
            AtcStage.APPROACH -> call + "cleared for the approach. Gear down, " +
                "landing lights on, report final."
            AtcStage.LANDING -> call + "cleared to land, " + runwayInUse() + ". " + wind
            AtcStage.VACATE -> call + "vacate when able, taxi to the gate. " +
                "Strobes off, taxi light on."
            AtcStage.PARKED -> call + "welcome in. Ground power is on. " +
                "Shut down when ready, beacon off last."
            AtcStage.EMERGENCY -> call + "emergency services are on their way. " +
                "Stay on this frequency."
        }
    }

    /** Pilot readback: confirms the current instruction out loud. */
    fun atcReadback(): String {
        atcReadBack = true
        return "Read back correct. " + when (atcStage) {
            AtcStage.PUSHBACK -> "Pushback approved, squawk " + squawkCode + "."
            AtcStage.TAXI -> "Taxi to " + runwayInUse() + ", hold short."
            AtcStage.LINE_UP -> "Line up and wait."
            AtcStage.TAKEOFF -> "Cleared for takeoff."
            AtcStage.DEPARTURE -> "Climbing, departure " + towerFrequency() + "."
            AtcStage.CRUISE -> "Maintaining cruise."
            AtcStage.DESCENT -> "Descending for the approach."
            AtcStage.APPROACH -> "Cleared approach, gear coming down."
            AtcStage.LANDING -> "Cleared to land."
            AtcStage.VACATE -> "Vacating, taxi to gate."
            AtcStage.PARKED -> "Parked, shutting down."
            AtcStage.EMERGENCY -> "Staying on frequency."
        }
    }

    /** Seat-of-the-pants report: turbulence, G, buffet, configuration. */
    fun flightFeeling(): String {
        val s = state
        val turb = when {
            s.altitudeFt <= 0.0 -> if (s.speedKt > 3.0) "ground bumps under the wheels" else "still on the ramp"
            s.turbulence < 0.15 -> "smooth air"
            s.turbulence < 0.35 -> "light chop"
            s.turbulence < 0.6 -> "moderate turbulence, the cabin is rattling"
            else -> "strong turbulence, hold on"
        }
        val buffetNote = if (s.buffet > 0.3) " The airframe is buffeting. " else " "
        return "Flight feeling: " + turb + "." + buffetNote +
            "G force " + String.format(java.util.Locale.US, "%.1f", s.gForce) + ". " +
            "Bank " + abs(s.bankDeg).toInt() + " degrees" +
            (if (s.bankDeg > 2.0) " right" else if (s.bankDeg < -2.0) " left" else ", wings level") +
            ". Pitch " + s.pitchDeg.toInt() + " degrees. " +
            (if (s.spoilersDeployed) "Spoilers up. " else "") +
            (if (s.reverseThrust) "Reverse thrust roaring. " else "")
    }

    // ------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------

    fun distanceToDestKm(): Double {
        return haversineKm(state.lat, state.lon, destLat, destLon)
    }

    /** Initial bearing from the aircraft to the destination, 0..360. */
    fun bearingToDest(): Double {
        val lat1 = degToRad(state.lat)
        val lat2 = degToRad(destLat)
        val dLon = degToRad(destLon - state.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalizeHeading(radToDeg(atan2(y, x)))
    }

    /**
     * Minutes to destination at current speed, ignoring wind and descent.
     * Returns [Double.POSITIVE_INFINITY] when almost stationary.
     */
    fun etaMinutes(): Double {
        if (state.speedKt < 10.0) return Double.POSITIVE_INFINITY
        val distanceNm = distanceToDestKm() / 1.852
        return distanceNm / state.speedKt * 60.0
    }

    /**
     * Landing quality, 0..100. 0 until a touchdown has happened.
     * A gentle touchdown at a sensible speed, gear down, flaps set,
     * wings level, scores near 100. Hard, fast or sloppy arrivals lose
     * points; a crash scores 0.
     */
    fun landingScore(): Int {
        if (state.phase == FlightPhase.CRASHED) return 0
        if (!landed) return 0

        var score = 100.0
        val sink = abs(touchdownVerticalSpeedFpm)
        // Up to -50 for a very hard arrival (about 1200 fpm).
        score -= (sink / 1200.0 * 50.0).coerceIn(0.0, 50.0)
        // Too fast over the threshold costs points.
        val idealSpeed = (if (touchdownStallSpeedKt > 0.0) {
            touchdownStallSpeedKt
        } else {
            stallSpeedKt()
        }) * 1.3
        if (touchdownSpeedKt > idealSpeed) {
            score -= min(25.0, (touchdownSpeedKt - idealSpeed) * 0.5)
        }
        score -= min(20.0, mistakes.size * 4.0)
        return score.toInt().coerceIn(0, 100)
    }

    // ------------------------------------------------------------------
    // Simulation step
    // ------------------------------------------------------------------

    fun tick(dtSec: Double): List<String> {
        val events = mutableListOf<String>()
        if (!dtSec.isFinite() || dtSec <= 0.0) return events
        if (state.phase == FlightPhase.CRASHED || state.phase == FlightPhase.PARKED) {
            return events
        }

        val dt = min(dtSec, 5.0)
        // Any positive altitude last step counts, so a gentle final
        // descent from a few feet still registers as a touchdown.
        val wasAirborne = state.altitudeFt > 0.0
        val previousPhase = state.phase
        state.elapsedSec += dt

        if (state.autopilot) {
            runAutopilot()
        }

        updateEngineSpool(dt)
        updateFlightFeeling(dt, events)
        updateSpeed(dt)
        updateTurn(dt)
        updateVertical(dt, events)
        movePosition(dt)
        burnFuel(dt, events)
        checkWarnings(events)
        updatePhase(events, wasAirborne)
        updateAtcStage(events)
        checkCallouts(events)

        if (state.phase != previousPhase &&
            state.phase != FlightPhase.CRASHED &&
            state.phase != FlightPhase.ROLLOUT
        ) {
            events.add("Phase: " + phaseName(state.phase))
        }
        return events
    }

    // ------------------------------------------------------------------
    // Physics pieces
    // ------------------------------------------------------------------

    private fun updateSpeed(dt: Double) {
        val hasFuel = state.fuelKg > 0.0
        val effectiveThrottle = if (hasFuel && state.enginesOn) state.throttle else 0.0

        var targetSpeed = effectiveThrottle * aircraft.maxSpeedKt
        if (state.gearDown && state.altitudeFt > 0.0) targetSpeed *= 0.95
        targetSpeed *= (1.0 - state.flaps * 0.03)

        // Ease toward the throttle's target speed.
        val response = min(1.0, dt * 0.12)
        state.speedKt += (targetSpeed - state.speedKt) * response

        // Pitch trades speed for height: nose up slows, nose down speeds up.
        if (state.altitudeFt > 0.0) {
            state.speedKt -= state.pitchDeg * dt * 0.6
        }

        if (state.brakes) {
            val brakeRate = if (state.altitudeFt <= 0.0) 12.0 else 2.0
            state.speedKt -= brakeRate * dt
        }

        state.speedKt = state.speedKt.coerceIn(0.0, aircraft.maxSpeedKt * 1.35)
    }

    private fun updateTurn(dt: Double) {
        if (state.speedKt > 10.0 && state.altitudeFt > 0.0) {
            // Standard approximate turn rate: degrees per second.
            val turnRate = 1091.0 * tan(degToRad(state.bankDeg)) / state.speedKt
            state.headingDeg = normalizeHeading(state.headingDeg + turnRate * dt)
        }
        if (!state.autopilot) {
            // Manual bank eases back toward wings level.
            val decay = max(0.0, 1.0 - dt * 0.5)
            state.bankDeg *= decay
            if (abs(state.bankDeg) < 0.1) state.bankDeg = 0.0
        }
    }

    private fun updateVertical(dt: Double, events: MutableList<String>) {
        val stall = stallSpeedKt()
        val onGround = state.altitudeFt <= 0.0

        if (onGround) {
            // Liftoff needs flying speed and a nose-up attitude.
            if (state.speedKt >= stall && state.pitchDeg > 2.0 &&
                state.phase != FlightPhase.ROLLOUT
            ) {
                state.verticalSpeedFpm = state.speedKt * 101.27 *
                    sin(degToRad(state.pitchDeg)) * 0.7
                state.altitudeFt += state.verticalSpeedFpm / 60.0 * dt
                if (state.altitudeFt > 0.0) {
                    hasBeenAirborne = true
                    events.add("Airborne")
                }
            } else {
                state.altitudeFt = 0.0
                state.verticalSpeedFpm = 0.0
            }
            return
        }

        hasBeenAirborne = true

        // Vertical speed from pitch and forward speed.
        var vs = state.speedKt * 101.27 * sin(degToRad(state.pitchDeg)) * 0.7

        // Below stall speed the wing stops lifting: the nose drops.
        if (state.speedKt < stall) {
            vs -= (stall - state.speedKt) * 35.0
        }

        state.verticalSpeedFpm = vs
        state.altitudeFt += vs / 60.0 * dt
        // Ground contact itself is judged in updatePhase.
        if (state.altitudeFt < 0.0) state.altitudeFt = 0.0
    }

    private fun movePosition(dt: Double) {
        if (state.speedKt <= 0.0) return
        val distanceNm = state.speedKt * dt / 3600.0
        val headingRad = degToRad(state.headingDeg)
        state.lat += cos(headingRad) * distanceNm / 60.0
        val lonScale = max(0.1, cos(degToRad(state.lat)))
        state.lon += sin(headingRad) * distanceNm / (60.0 * lonScale)
        state.lat = state.lat.coerceIn(-90.0, 90.0)
        if (state.lon > 180.0) state.lon -= 360.0
        if (state.lon < -180.0) state.lon += 360.0
    }

    private fun burnFuel(dt: Double, events: MutableList<String>) {
        if (state.fuelKg <= 0.0) {
            state.fuelKg = 0.0
            if (!emptyFuelWarned && hasBeenAirborne) {
                emptyFuelWarned = true
                events.add("Fuel empty: engines stopped")
                mistakes.add("Ran out of fuel")
            }
            return
        }
        val burn = aircraft.fuelBurnKgPerHour *
            (if (state.enginesOn) 0.15 + 0.85 * state.throttle
             else if (state.apuOn) 0.02 else 0.0) * dt / 3600.0
        state.fuelKg = max(0.0, state.fuelKg - burn)

        val tenMinutesOfFuel = aircraft.fuelBurnKgPerHour / 6.0
        if (!lowFuelWarned && state.fuelKg < tenMinutesOfFuel && hasBeenAirborne) {
            lowFuelWarned = true
            events.add("Low fuel warning")
        }
    }

    private fun checkWarnings(events: MutableList<String>) {
        val airborne = state.altitudeFt > 20.0

        val stalling = airborne && state.speedKt < stallSpeedKt() &&
            state.phase != FlightPhase.LANDING
        if (stalling) {
            if (!stallActive) {
                stallActive = true
                mistakes.add("Stall")
            }
            warn(events, "stall", "Stall warning: nose down, add power")
        } else {
            stallActive = false
        }

        val overspeeding = state.speedKt > aircraft.maxSpeedKt
        if (overspeeding) {
            if (!overspeedActive) {
                overspeedActive = true
                mistakes.add("Overspeed")
            }
            warn(events, "overspeed", "Overspeed warning: reduce throttle")
        } else {
            overspeedActive = false
        }

        if (airborne && abs(state.bankDeg) > 35.0) {
            warn(events, "bank", "Bank angle warning")
        }
        if (airborne && state.verticalSpeedFpm < -2500.0 &&
            state.altitudeFt < 3000.0
        ) {
            warn(events, "sink", "Sink rate warning: pull up")
        }
        if (state.phase == FlightPhase.APPROACH && !state.gearDown &&
            state.altitudeFt < 1500.0
        ) {
            warn(events, "gear", "Gear warning: landing gear is up")
        }
    }

    private fun updatePhase(events: MutableList<String>, wasAirborne: Boolean) {
        // Touchdown / ground collision first: it decides the flight.
        if (wasAirborne && state.altitudeFt <= 0.0) {
            handleGroundContact(events)
            return
        }

        val distanceKm = distanceToDestKm()
        val alt = state.altitudeFt
        val speed = state.speedKt

        state.phase = when {
            state.phase == FlightPhase.ROLLOUT && speed < 5.0 -> {
                events.add("Parked. Landing score: " + landingScore())
                FlightPhase.PARKED
            }
            state.phase == FlightPhase.ROLLOUT -> FlightPhase.ROLLOUT
            alt <= 0.0 && speed < 5.0 && !hasBeenAirborne -> FlightPhase.GATE
            alt <= 0.0 && speed < stallSpeedKt() * 0.8 -> FlightPhase.TAXI
            alt <= 0.0 -> FlightPhase.TAKEOFF
            alt < 500.0 && state.verticalSpeedFpm < 0.0 -> FlightPhase.LANDING
            distanceKm < 20.0 && alt < 4000.0 -> FlightPhase.APPROACH
            alt < aircraft.cruiseAltFt * 0.85 &&
                state.verticalSpeedFpm < -200.0 -> FlightPhase.DESCENT
            alt >= aircraft.cruiseAltFt * 0.9 -> FlightPhase.CRUISE
            state.verticalSpeedFpm > 200.0 -> FlightPhase.CLIMB
            else -> state.phase
        }
    }

    private fun handleGroundContact(events: MutableList<String>) {
        state.altitudeFt = 0.0
        val sinkRate = state.verticalSpeedFpm
        touchdownDistanceKm = distanceToDestKm()

        val crashed = sinkRate < -1200.0 ||
            abs(state.bankDeg) > 30.0 ||
            !state.gearDown

        if (crashed) {
            state.phase = FlightPhase.CRASHED
            state.speedKt = 0.0
            state.throttle = 0.0
            state.enginesOn = false
            val reason = when {
                !state.gearDown -> "Landed with gear up"
                sinkRate < -1200.0 -> "Hit the ground too hard"
                abs(state.bankDeg) > 30.0 -> "Hit the ground banked over"
                else -> "Flew into the ground"
            }
            mistakes.add(reason)
            events.add("Crashed: " + reason)
            return
        }

        // A real touchdown.
        landed = true
        touchdownVerticalSpeedFpm = sinkRate
        touchdownSpeedKt = state.speedKt
        touchdownStallSpeedKt = stallSpeedKt()
        state.phase = FlightPhase.ROLLOUT
        state.spoilersDeployed = true
        state.reverseThrust = state.speedKt > 40.0
        state.pitchDeg = 0.0
        state.bankDeg = 0.0
        state.verticalSpeedFpm = 0.0

        val quality = when {
            sinkRate >= -150.0 -> "smooth"
            sinkRate >= -400.0 -> "firm"
            else -> "hard"
        }
        if (sinkRate < -600.0) mistakes.add("Hard landing")
        if (touchdownSpeedKt > stallSpeedKt() * 1.6) {
            mistakes.add("Touched down too fast")
        }
        if (state.flaps == 0) mistakes.add("Landed with no flaps")
        val awayKm = touchdownDistanceKm ?: 0.0
        if (awayKm > 10.0) mistakes.add("Landed away from destination")
        events.add(
            "Touchdown: " + quality + " landing, sink " +
                abs(sinkRate).toInt() + " feet per minute" +
                if (awayKm > 10.0) {
                    ", " + awayKm.toInt() + " kilometres from destination"
                } else {
                    ""
                }
        )
    }

    // ------------------------------------------------------------------
    // Engine spool, flight feeling, ATC progression, callouts
    // ------------------------------------------------------------------

    private fun updateEngineSpool(dt: Double) {
        val target = if (state.enginesOn && state.fuelKg > 0.0) {
            0.25 + 0.75 * state.throttle
        } else 0.0
        val jet = aircraft.name.contains("Jet") || aircraft.name == "Airliner"
        val rate = if (target > state.engineSpool) (if (jet) 0.25 else 0.6) else 0.8
        state.engineSpool += (target - state.engineSpool) * min(1.0, dt * rate)
        if (state.engineSpool < 0.01) state.engineSpool = 0.0
    }

    private fun updateFlightFeeling(dt: Double, events: MutableList<String>) {
        val s = state
        // Deterministic chop: layered sines, bumpier low and fast, calm
        // in high cruise. No randomness, so tests and replays agree.
        val t = s.elapsedSec
        val chop = 0.5 + 0.5 * sin(t * 0.9) * sin(t * 0.37 + 1.3)
        val lowAir = when {
            s.altitudeFt <= 0.0 -> 0.0
            s.altitudeFt < 3000.0 -> 0.45
            s.altitudeFt < 10000.0 -> 0.25
            else -> 0.10
        }
        val phaseKick = when (s.phase) {
            FlightPhase.CLIMB, FlightPhase.DESCENT -> 0.12
            FlightPhase.APPROACH, FlightPhase.LANDING -> 0.15
            else -> 0.0
        }
        s.turbulence = if (s.altitudeFt <= 0.0) 0.0
            else (chop * lowAir + phaseKick).coerceIn(0.0, 1.0)
        // Buffet near the stall and past maximum speed.
        val stallRatio = if (stallSpeedKt() > 0.0) s.speedKt / stallSpeedKt() else 2.0
        s.buffet = when {
            s.altitudeFt <= 0.0 -> 0.0
            stallRatio < 1.15 -> (1.15 - stallRatio).coerceIn(0.0, 1.0)
            s.speedKt > aircraft.maxSpeedKt -> 0.6
            else -> 0.0
        }
        // G from bank (level turn) plus vertical acceleration feel.
        val bankG = 1.0 / max(0.5, cos(degToRad(s.bankDeg)))
        s.gForce = (bankG + s.turbulence * 0.25 * sin(t * 2.1)).coerceIn(0.2, 3.0)
        if (s.phase == FlightPhase.ROLLOUT && s.speedKt < 40.0) {
            s.reverseThrust = false
        }
        // Announce turbulence band changes, not every bump.
        val band = when {
            s.turbulence < 0.15 -> 0
            s.turbulence < 0.35 -> 1
            s.turbulence < 0.6 -> 2
            else -> 3
        }
        if (band != lastTurbulenceBand && s.altitudeFt > 100.0) {
            lastTurbulenceBand = band
            events.add(when (band) {
                0 -> "Smooth air again"
                1 -> "Light chop"
                2 -> "Moderate turbulence: cabin signs on"
                else -> "Strong turbulence: slow down, cabin secure"
            })
            if (band >= 2) state.lightsOn.add(AircraftLight.CABIN_SIGNS)
        }
        // Taxi / takeoff-roll bumps through the seat.
        if (s.altitudeFt <= 0.0 && s.speedKt > 15.0 &&
            s.elapsedSec - lastGroundBumpAtSec > 20.0
        ) {
            lastGroundBumpAtSec = s.elapsedSec
            events.add("Ground bumps: runway joints under the wheels")
        }
    }

    private fun updateAtcStage(events: MutableList<String>) {
        val next = when (state.phase) {
            FlightPhase.GATE -> if (state.speedKt > 3.0) AtcStage.TAXI else AtcStage.PUSHBACK
            FlightPhase.TAXI -> if (state.speedKt > stallSpeedKt() * 0.45) AtcStage.TAKEOFF else AtcStage.LINE_UP
            FlightPhase.TAKEOFF -> AtcStage.TAKEOFF
            FlightPhase.CLIMB -> AtcStage.DEPARTURE
            FlightPhase.CRUISE -> AtcStage.CRUISE
            FlightPhase.DESCENT -> AtcStage.DESCENT
            FlightPhase.APPROACH -> AtcStage.APPROACH
            FlightPhase.LANDING -> AtcStage.LANDING
            FlightPhase.ROLLOUT -> AtcStage.VACATE
            FlightPhase.PARKED -> AtcStage.PARKED
            FlightPhase.CRASHED -> AtcStage.EMERGENCY
        }
        if (next != atcStage) {
            atcStage = next
            atcReadBack = false
        }
        if (lastAtcAnnounced != atcStage) {
            lastAtcAnnounced = atcStage
            events.add(atcInstruction())
        }
        // Lights discipline reminders, throttled like other warnings.
        if (state.phase == FlightPhase.TAXI &&
            AircraftLight.TAXI !in state.lightsOn && state.speedKt > 3.0
        ) warn(events, "taxilight", "Taxi light is off")
        if ((state.phase == FlightPhase.TAKEOFF || state.phase == FlightPhase.APPROACH) &&
            (AircraftLight.LANDING !in state.lightsOn || AircraftLight.STROBE !in state.lightsOn)
        ) warn(events, "landinglights", "Landing and strobe lights check")
        if (!state.enginesOn && state.throttle > 0.1 && state.altitudeFt <= 0.0) {
            warn(events, "enginesoff", "Engines are off: throttle will not move the aircraft")
        }
    }

    private fun checkCallouts(events: MutableList<String>) {
        val s = state
        if (!rotateCalled && s.phase == FlightPhase.TAKEOFF &&
            s.speedKt >= stallSpeedKt() * 0.95
        ) {
            rotateCalled = true
            events.add("Rotate: nose up gently")
        }
        if (!positiveClimbCalled && s.altitudeFt > 100.0 &&
            s.verticalSpeedFpm > 200.0
        ) {
            positiveClimbCalled = true
            events.add("Positive climb: gear up when ready")
        }
        // Radio-altimeter style callouts on the way down.
        if (s.verticalSpeedFpm < 0.0 && s.altitudeFt > 0.0 &&
            distanceToDestKm() < 25.0
        ) {
            for (mark in listOf(1000, 500, 200, 100, 50, 30, 10)) {
                if (s.altitudeFt <= mark && mark !in altitudeCalloutsDone) {
                    altitudeCalloutsDone.add(mark)
                    events.add(
                        if (mark == 50) "Fifty: flare soon"
                        else if (mark == 10) "Ten: hold it off"
                        else "$mark feet"
                    )
                    break
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Autopilot
    // ------------------------------------------------------------------

    /**
     * Simple autopilot: steers toward the destination, climbs to cruise,
     * descends on a rough glide path, configures gear and flaps, lands
     * and brakes to a stop. It only sets the same controls a pilot can.
     */
    private fun runAutopilot() {
        val distanceKm = distanceToDestKm()
        val alt = state.altitudeFt
        val stall = stallSpeedKt()

        // On the ground before flight: full power, rotate at flying speed.
        if (alt <= 0.0 && !hasBeenAirborne) {
            state.enginesOn = true
            setLightsForPhase()
            state.brakes = false
            state.gearDown = true
            if (state.flaps < 1) state.flaps = 1
            state.throttle = 1.0
            state.bankDeg = 0.0
            state.pitchDeg = if (state.speedKt >= stall) 10.0 else 0.0
            steerTowardDestination()
            return
        }

        // Rollout after touchdown: idle, brake, stay straight.
        if (state.phase == FlightPhase.ROLLOUT) {
            setLightsForPhase()
            state.throttle = 0.0
            state.brakes = true
            state.pitchDeg = 0.0
            state.bankDeg = 0.0
            return
        }

        steerTowardDestination()

        val glideFtPerKm = 180.0
        val targetAltFt = min(aircraft.cruiseAltFt.toDouble(), distanceKm * glideFtPerKm)
        val altError = targetAltFt - alt
        val targetSpeedKt = when {
            distanceKm < 3.0 -> stall * 1.3
            distanceKm < 10.0 -> stall * 1.5
            distanceKm < 25.0 -> min(aircraft.maxSpeedKt * 0.55, stall * 2.2)
            else -> aircraft.maxSpeedKt * 0.85
        }
        if (distanceKm < 15.0) state.gearDown = true else if (alt > 500.0) state.gearDown = false
        state.flaps = when {
            distanceKm < 5.0 -> 3
            distanceKm < 12.0 -> 2
            alt > 1000.0 && state.speedKt > stall * 1.6 -> 0
            else -> state.flaps
        }
        val onGlide = distanceKm * glideFtPerKm < aircraft.cruiseAltFt
        var desiredVs = (if (onGlide) -state.speedKt * 5.56 else 0.0) + (altError * 0.8).coerceIn(-800.0, 2000.0)
        if (altError > 1000.0) desiredVs = max(desiredVs, 1200.0)
        desiredVs = desiredVs.coerceIn(-1800.0, 2500.0)
        if (distanceKm < 3.0 && alt < 120.0) desiredVs = -150.0
        val denom = max(state.speedKt, stall) * 101.27 * 0.7
        state.pitchDeg = radToDeg(asin((desiredVs / denom).coerceIn(-0.9, 0.9))).coerceIn(-8.0, 12.0)
        val factor = (if (state.gearDown && alt > 0.0) 0.95 else 1.0) * (1.0 - state.flaps * 0.03)
        val feedforward = targetSpeedKt / (aircraft.maxSpeedKt * factor)
        state.throttle = (feedforward + (targetSpeedKt - state.speedKt) / aircraft.maxSpeedKt).coerceIn(0.05, 1.0)
        if (altError > 1000.0 && state.throttle < 0.8) state.throttle = 0.8
        if (distanceKm < 3.0 && alt < 120.0) state.throttle = min(state.throttle, 0.25)
    }

    private fun steerTowardDestination() {
        val error = headingErrorDeg(bearingToDest(), state.headingDeg)
        state.bankDeg = (error * 1.2).coerceIn(-25.0, 25.0)
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    private fun warn(events: MutableList<String>, key: String, message: String) {
        val last = lastWarningAtSec[key]
        if (last == null || state.elapsedSec - last >= 10.0) {
            lastWarningAtSec[key] = state.elapsedSec
            events.add(message)
        }
    }

    private fun phaseName(phase: FlightPhase): String {
        return when (phase) {
            FlightPhase.GATE -> "at the gate"
            FlightPhase.TAXI -> "taxi"
            FlightPhase.TAKEOFF -> "takeoff"
            FlightPhase.CLIMB -> "climb"
            FlightPhase.CRUISE -> "cruise"
            FlightPhase.DESCENT -> "descent"
            FlightPhase.APPROACH -> "approach"
            FlightPhase.LANDING -> "landing"
            FlightPhase.ROLLOUT -> "rollout"
            FlightPhase.PARKED -> "parked"
            FlightPhase.CRASHED -> "crashed"
        }
    }

    private fun haversineKm(
        lat1: Double, lon1: Double, lat2: Double, lon2: Double
    ): Double {
        val earthRadiusKm = 6371.0
        val dLat = degToRad(lat2 - lat1)
        val dLon = degToRad(lon2 - lon1)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(degToRad(lat1)) * cos(degToRad(lat2)) *
            sin(dLon / 2.0) * sin(dLon / 2.0)
        return 2.0 * earthRadiusKm * asin(min(1.0, sqrt(a)))
    }

    private fun normalizeHeading(deg: Double): Double {
        var result = deg % 360.0
        if (result < 0.0) result += 360.0
        return result
    }

    /** Signed smallest turn from [fromDeg] to [toDeg], -180..180. */
    private fun headingErrorDeg(toDeg: Double, fromDeg: Double): Double {
        var error = (toDeg - fromDeg) % 360.0
        if (error > 180.0) error -= 360.0
        if (error < -180.0) error += 360.0
        return error
    }

    private fun degToRad(deg: Double): Double = deg * PI / 180.0

    private fun radToDeg(rad: Double): Double = rad * 180.0 / PI
}
