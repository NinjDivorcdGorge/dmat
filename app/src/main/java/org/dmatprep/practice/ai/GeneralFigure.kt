package org.dmatprep.practice.ai

import org.dmatprep.practice.domain.FigureKind
import org.dmatprep.practice.domain.FigureRow
import org.dmatprep.practice.domain.GeneralFigure
import org.json.JSONObject

internal fun decodeGeneralFigure(item: JSONObject, generated: Boolean): GeneralFigure? {
    if (!generated && !item.has("figures")) return null
    val figures = item.getJSONArray("figures")
    if (figures.length() == 0) return null
    require(figures.length() == 1)
    val figure = figures.getJSONObject(0)
    val kind = when (figure.getString("kind")) {
        "table" -> FigureKind.TABLE
        "bar_chart" -> FigureKind.BAR_CHART
        else -> throw IllegalArgumentException("Unknown figure kind")
    }
    fun JSONObject.label(key: String, max: Int) = (get(key) as? String).orEmpty().trim().also {
        require(it.length in 1..max && it.none(Char::isISOControl))
        require("://" !in it)
    }
    val rows = figure.getJSONArray("rows")
    require(rows.length() in 2..6)
    val values = List(rows.length()) { index ->
        val row = rows.getJSONObject(index)
        FigureRow(row.label("label", 70), row.label("value", 90))
    }
    require(values.distinctBy { it.label.lowercase() }.size == values.size)
    if (kind == FigureKind.BAR_CHART) {
        val numbers = values.map { row ->
            val number = requireNotNull(row.value.toDoubleOrNull())
            require(number.isFinite() && number >= 0.0 && row.value.length <= 18)
            number
        }
        require(numbers.any { it > 0.0 })
    }
    return GeneralFigure(kind, figure.label("caption", 160), figure.label("labelHeader", 60),
        figure.label("valueHeader", 60), values)
}
