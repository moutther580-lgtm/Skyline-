package com.awazparwaz.app

import com.awazparwaz.app.content.careerRanks
import com.awazparwaz.app.content.missions
import com.awazparwaz.app.data.Airport
import com.awazparwaz.app.data.Airports
import com.awazparwaz.app.data.WeatherClient
import com.awazparwaz.app.sim.AircraftLight
import com.awazparwaz.app.sim.AtcStage
import com.awazparwaz.app.sim.FlightPhase
import com.awazparwaz.app.sim.SimEngine
import com.awazparwaz.app.sim.aircraftTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {

    @Test fun airportsUniqueAndPakistanFirst() {
        assertEquals(Airports.all.size, Airports.all.map { it.code }.distinct().size)
        assertTrue(Airports.all.size >= 100)
        assertNotNull(Airports.byCode("LYP"))
        assertEquals("LHE", Airports.byCode(" lhe ")?.code)
        assertNull(Airports.byCode("XXX"))
    }

    @Test fun airportDataSane() {
        for (a in Airports.all) {
            assertTrue(a.code, a.lat in -90.0..90.0 && a.lon in -180.0..180.0)
            assertTrue(a.code, a.runwayHeading in 0..360)
            assertTrue(a.code, a.runwayLengthM >= 1000)
            assertTrue(a.code, a.effectiveRegion.isNotBlank())
            if (a.country == "Pakistan") assertTrue(a.code, a.province.isNotBlank())
        }
    }

    @Test fun distanceAndBearing() {
        val a = Airports.byCode("LYP")!!
        val b = Airports.byCode("LHE")!!
        assertTrue(Airports.distanceKm(a, b) in 120.0..150.0)
        assertTrue(Airports.bearingDeg(a, b) in 70..95)
        assertEquals(0.0, Airports.distanceKm(a, a), 0.001)
    }

    @Test fun antipodalDistanceIsNotNaN() {
        val a = Airport("AAA", "A", "A", "X", 0.0, 0.0, 0, 0, 3000)
        val b = Airport("BBB", "B", "B", "Y", 0.0, 180.0, 0, 0, 3000)
        val d = Airports.distanceKm(a, b)
        assertTrue(d.isFinite())
        assertTrue(d in 19000.0..21000.0)
    }

    @Test fun airportSearchWordsAndProvince() {
        assertTrue(Airports.search("lahore punjab").any { it.code == "LHE" })
        assertTrue(Airports.search("karachi pakistan").any { it.code == "KHI" })
        val punjab = Airports.search("Punjab").map { it.code }
        assertTrue(punjab.containsAll(listOf("LYP", "LHE", "MUX", "SKT")))
        assertTrue(Airports.search(region = "Central Asia").any { it.code == "TAS" })
        assertTrue(Airports.search(pakistanOnly = true).all { it.country == "Pakistan" })
        assertTrue(Airports.search("zzzznope").isEmpty())
    }

    @Test fun weatherSimulatedDeterministicAndInvalidCoordsRejected() {
        assertEquals(WeatherClient.simulated("LHE"), WeatherClient.simulated("lhe"))
        assertTrue(WeatherClient.simulated("LHE").contains("Simulated weather"))
        // Invalid coordinates must fail before any network call.
        assertNull(WeatherClient.fetchMetarLike(91.0, 0.0))
        assertNull(WeatherClient.fetchMetarLike(0.0, 181.0))
        assertNull(WeatherClient.fetchMetarLike(Double.NaN, 0.0))
    }

    @Test fun careerContentConsistent() {
        for (m in missions) {
            assertNotNull(m.title, Airports.byCode(m.fromCode))
            assertNotNull(m.title, Airports.byCode(m.toCode))
            assertTrue(m.title, m.fromCode != m.toCode)
            assertTrue(m.title, m.rewardCoins > 0)
        }
        assertEquals(0, careerRanks.first().xpRequired)
        assertEquals(
            careerRanks.map { it.xpRequired }.sorted().distinct(),
            careerRanks.map { it.xpRequired }
        )
    }

    @Test fun simIgnoresNonFiniteInputs() {
        val e = SimEngine(31.36, 72.99, 31.52, 74.40, aircraftTypes[0])
        e.setThrottle(0.5)
        e.setThrottle(Double.NaN)
        e.pitchUp(Double.NaN)
        e.turnLeft(Double.POSITIVE_INFINITY)
        assertTrue(e.tick(Double.NaN).isEmpty())
        assertTrue(e.tick(-1.0).isEmpty())
        assertEquals(0.5, e.state.throttle, 0.001)
        assertEquals(0.0, e.state.elapsedSec, 0.001)
        assertTrue(e.state.speedKt.isFinite() && e.state.headingDeg.isFinite())
    }

    @Test fun gentleLandingFarFromDestinationParksButDoesNotCompleteRoute() {
        // Destination is Lahore, about 135 km away; land gently at origin.
        val e = SimEngine(31.36, 72.99, 31.52, 74.40, aircraftTypes[0])
        e.state.altitudeFt = 100.0
        e.state.speedKt = 70.0
        e.state.pitchDeg = -2.0
        e.state.flaps = 2
        e.state.gearDown = true
        e.state.phase = FlightPhase.DESCENT
        repeat(200) {
            if (e.state.phase == FlightPhase.ROLLOUT) {
                e.setThrottle(0.0)
                e.state.brakes = true
            }
            e.tick(2.0)
            if (e.state.phase == FlightPhase.PARKED ||
                e.state.phase == FlightPhase.CRASHED
            ) return@repeat
        }
        assertEquals(FlightPhase.PARKED, e.state.phase)
        assertTrue((e.touchdownDistanceKm ?: 0.0) > 10.0)
        assertFalse(e.landedAtDestination())
        assertTrue(e.mistakes.contains("Landed away from destination"))
    }

    @Test fun fuelIsLoadedForRoutePlusReserve() {
        // Longest career route, Lahore to London in the Airliner: a fixed
        // six-hour tank could never finish it.
        val longHaul = SimEngine(31.5216, 74.4036, 51.4700, -0.4543, aircraftTypes[3])
        assertTrue(longHaul.state.fuelKg > aircraftTypes[3].fuelBurnKgPerHour * 6.0)
        // Short hop still gets at least one hour at full-throttle burn.
        val hop = SimEngine(31.36, 72.99, 31.52, 74.40, aircraftTypes[0])
        assertTrue(hop.state.fuelKg >= aircraftTypes[0].fuelBurnKgPerHour)
        assertTrue(hop.state.fuelKg < longHaul.state.fuelKg)
    }

    @Test fun autopilotTrainerLands() {
        val e = SimEngine(31.36, 72.99, 31.52, 74.40, aircraftTypes[0])
        e.toggleAutopilot()
        repeat(4000) {
            e.tick(2.0)
            if (e.state.phase == FlightPhase.PARKED ||
                e.state.phase == FlightPhase.CRASHED
            ) return@repeat
        }
        assertEquals(FlightPhase.PARKED, e.state.phase)
        assertTrue(e.landedAtDestination())
    }

    @Test fun lightsEnginesAndAtcSystems() {
        val e = SimEngine(31.36, 72.99, 31.52, 74.40, aircraftTypes[2])
        assertTrue(e.isLightOn(AircraftLight.BEACON))
        assertFalse(e.isLightOn(AircraftLight.LANDING))
        assertTrue(e.toggleLight(AircraftLight.LANDING))
        assertTrue(e.lightsStatus().contains("Landing lights"))
        e.state.phase = FlightPhase.TAXI
        e.setLightsForPhase()
        assertTrue(e.isLightOn(AircraftLight.TAXI))
        // Shutdown needs idle + stopped; restart needs beacon.
        assertTrue(e.toggleEngines().contains("shut down"))
        e.setLight(AircraftLight.BEACON, false)
        assertTrue(e.toggleEngines().contains("Beacon"))
        e.setLight(AircraftLight.BEACON, true)
        assertTrue(e.toggleEngines().contains("starting"))
        assertTrue(e.engineGauges().contains("N1"))
        assertTrue(e.toggleApu().contains("APU running"))
        // ATC: pushback first, squawk stable, readback matches stage.
        assertEquals(AtcStage.PUSHBACK, e.atcStage)
        assertTrue(e.atcInstruction().contains("Squawk"))
        assertTrue(e.atcReadback().contains("Pushback"))
        assertTrue(e.towerFrequency().toDouble() in 118.0..136.0)
        assertTrue(e.runwayInUse().startsWith("runway "))
    }

    @Test fun flightFeelingAndCallouts() {
        val e = SimEngine(31.36, 72.99, 31.52, 74.40, aircraftTypes[0])
        e.state.altitudeFt = 2000.0
        e.state.speedKt = 90.0
        e.state.phase = FlightPhase.CLIMB
        repeat(20) { e.tick(2.0) }
        assertTrue(e.state.turbulence in 0.0..1.0)
        assertTrue(e.state.gForce in 0.2..3.0)
        assertTrue(e.flightFeeling().contains("Flight feeling"))
        assertTrue(e.state.engineSpool in 0.0..1.0)
    }
}
