package org.freeroots.app.ui

import org.freeroots.app.R
import org.freeroots.core.Measure

internal data class UnitLabel(val measure: Measure, val label: Int) {
    fun display(value: Double?) = value?.let(measure::fromBase)?.let { java.math.BigDecimal.valueOf(it)
        .setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() }

    fun read(value: Double?) = value?.let(measure::toBase)
}

internal enum class UnitSystem(val height: UnitLabel, val volume: UnitLabel, val short: UnitLabel, val long: UnitLabel) {
    METRIC(UnitLabel(Measure.CENTIMETRE, R.string.unit_cm), UnitLabel(Measure.LITRE, R.string.unit_l),
        UnitLabel(Measure.METRE, R.string.unit_m), UnitLabel(Measure.KILOMETRE, R.string.unit_km)),
    US(UnitLabel(Measure.INCH, R.string.unit_in), UnitLabel(Measure.US_GALLON, R.string.unit_us_gal),
        UnitLabel(Measure.FOOT, R.string.unit_ft), UnitLabel(Measure.MILE, R.string.unit_mi)),
    IMPERIAL(UnitLabel(Measure.INCH, R.string.unit_in), UnitLabel(Measure.IMPERIAL_GALLON, R.string.unit_uk_gal),
        UnitLabel(Measure.FOOT, R.string.unit_ft), UnitLabel(Measure.MILE, R.string.unit_mi))
}

internal fun MainActivity.units(): UnitSystem =
    UnitSystem.entries[getSharedPreferences("display", MODE_PRIVATE_VALUE).getInt("units", 0).coerceIn(UnitSystem.entries.indices)]

internal fun MainActivity.labelUnit(label: Int, unit: UnitLabel) = getString(R.string.field_unit, getString(label), getString(unit.label))
internal fun MainActivity.distanceLabel(metres: Double): String {
    val units = units()
    val unit = if (metres >= units.long.measure.basePerUnit) units.long else units.short
    return getString(R.string.measured_distance, count(unit.measure.fromBase(metres)), getString(unit.label))
}
