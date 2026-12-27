# Flight feeling, tower ATC, engine and lights

Original Awaz Parwaz systems. No Eurofly name, sounds, text, data or
interface is copied; the feature *ideas* a pilot expects (tower sequence,
lights discipline, engine gauges, seat-of-the-pants feeling) are built
from scratch in SimCore.kt so they are testable without Android.

## Tower / ATC sequence
Pushback (with squawk + wind) -> taxi -> line up -> takeoff clearance ->
departure (frequency) -> cruise -> descent -> approach -> landing
clearance -> vacate -> parked; emergency stage on crash. The tower
speaks automatically when the stage changes, the Radio button repeats
the instruction, and Read back (button or double tap) confirms it.
Runway designator and tower frequency stay fixed for the flight.

## Lights panel
Navigation, beacon, strobe, taxi, landing, logo, wing and cabin signs,
each a labelled TalkBack toggle that speaks its purpose. "Set lights
for this phase" is the assisted switch; "Hear lights checklist" says
what is on and what the phase still wants. Taxiing without the taxi
light, or takeoff/approach without landing + strobe, earns a reminder.

## Engine / APU
Engines start running so a first flight is never trapped. Shutdown
needs idle throttle and a stopped aircraft; restart needs the beacon
on and fuel aboard. APU toggles separately. Gauges speak N1 (jets) or
propeller RPM, exhaust temperature, oil pressure and fuel. Spool rises
slowly on jets, faster on props, and throttle does nothing with
engines off.

## Flight feeling
Deterministic turbulence (bumpier low, calm in high cruise), stall /
overspeed buffet, G force from bank, ground bumps on the roll,
rotate and positive-climb calls, radio-altimeter callouts
1000/500/200/100/50 flare/30/10, spoilers + reverse thrust on
touchdown. Turbulence and bumps buzz the phone; tower calls tap and
play radio static. "Hear flight feeling" reports it on demand.

Honest gap: local compile/APK test not run (no Java/Android SDK on
this machine); first build is GitHub Actions, push still blocked.
