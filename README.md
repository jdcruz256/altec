# ALTEC

**ALTEC: Appliance-Level Tracking for Electricity Consumption Estimation and Cost Analysis Application**

A Java Swing desktop program that estimates household electricity use and cost from the wattage, quantity
and ON time of each appliance. It gives **estimates**, not meter readings.

## Run the program

Needs Java 17 or newer.

    cd src
    javac altec.java
    java altec

Data are saved in the `ALTEC` folder inside your home folder (`altec_appliances.csv`, `altec_records.csv`,
`altec_settings.txt`).

## Check programs (in `tests/`)

| Program | What it does |
|---|---|
| `AltecCheck.java` | Checks the kWh and cost formula and the sort on the real `Appliance` class. |
| `CollectionBenchmark.java` | Times `ArrayList`, `HashMap` and `List.sort`. |
| `real-code-check/` | Runs test cases TV-01 to TV-17 on the real program (see its README). |

    javac -d out src/altec.java tests/AltecCheck.java
    java -cp out AltecCheck

    javac -d out tests/CollectionBenchmark.java
    java -cp out CollectionBenchmark

## Group

- Cabatbat, Geo T.
- Cruz, Joseph Daniel M.
- Saputalo, Sandranika B.

Course: CIT 10333P. Instructor: Mr Maxil S. Urocay.
