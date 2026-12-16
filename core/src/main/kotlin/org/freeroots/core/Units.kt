package org.freeroots.core

enum class Measure(val basePerUnit: Double, val offset: Double = 0.0) {
    METRE(1.0), KILOMETRE(1000.0), FOOT(0.3048), MILE(1609.344),
    CENTIMETRE(1.0), INCH(2.54),
    LITRE(1.0), US_GALLON(3.785411784), IMPERIAL_GALLON(4.54609),
    KILOGRAM(1.0), POUND(0.45359237), CELSIUS(1.0), FAHRENHEIT(5.0 / 9, 32.0);

    fun fromBase(value: Double) = value / basePerUnit + offset
    fun toBase(value: Double) = (value - offset) * basePerUnit
}
