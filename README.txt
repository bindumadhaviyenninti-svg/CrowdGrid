CrowdGrid v7 (JavaFX + SQLite + JDBC)

IntelliJ: File > Open > select pom.xml > Open as Project. Wait for Maven.
Run: src/main/java/crowdgrid/Launcher.java (green arrow next to main).

Student sign in: name (e.g. Aarav Sharma, Asha, S1) + password 123.
Organiser sign in: use top-right "Sign in as Organiser", then Abir Sen / 123.
  - Create events (name, category, club, time, seats)
  - Edit priority order on your events
  - New events show on the student dashboard and are bookable

Profile: click your name (top right) > My profile.
Console check (no window): Program arguments --test (includes organiser edit/cancel persistence checks)

Version 7.5 scheduling update:
- Create/Edit Event now has separate Start date and End date calendars.
- Supports multi-day events such as hackathons spanning multiple days.
- Start and end clocks use 12-hour time with AM/PM.
- Event time displays use AM/PM consistently.
- Run `mvn javafx:run` to launch, or `mvn -q compile` to compile.
- Run `mvn -q exec:java -Dexec.mainClass=crowdgrid.Launcher -Dexec.args=--test` only if an exec plugin is configured; otherwise run Launcher with --test from IntelliJ.

Version 7.6 organiser reschedule clash handling:
- If an organiser edits event dates/times and two events a student is already registered for now overlap, the student sees a warning on their next Dashboard, Events, or My Bookings visit.
- The warning offers Cancel [event 1], Cancel [event 2], or Decide later. Both confirmed and waitlisted registrations are checked.
- Only events from the same known organiser are compared. Confirmed cancellations retain the existing waitlist promotion behavior.
