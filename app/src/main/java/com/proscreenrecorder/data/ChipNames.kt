package com.proscreenrecorder.data

/**
 * Android reports a part code such as "SM6375"; people know the sales name. Snapdragon names are
 * from Qualcomm's published line-up. An unlisted part is shown by its code, never guessed.
 */
object ChipNames {
    private val snapdragon = mapOf(
        "SM4250" to "460", "SM4350" to "480", "SM4350-AC" to "480+", "SM4375" to "4 Gen 1",
        "SM4450" to "4 Gen 2", "SM4450-AF" to "4 Gen 4", "SM4635" to "4s Gen 2", "SM4850" to "4 Gen 5",
        "SM6115" to "662", "SM6115-AC" to "6s 4G Gen 1", "SM6125" to "665", "SM6150" to "675",
        "SM6150-AC" to "678", "SM6225" to "680", "SM6225-AD" to "685", "SM6225-AF" to "6s 4G Gen 2",
        "SM6350" to "690", "SM6375" to "695", "SM6375-AC" to "6s Gen 3", "SM6435" to "6s Gen 4",
        "SM6450" to "6 Gen 1", "SM6475" to "6 Gen 3", "SM6650" to "6 Gen 4", "SM6850" to "6 Gen 5",
        "SM7125" to "720G", "SM7150-AA" to "730", "SM7150-AC" to "732G", "SM7225" to "750G",
        "SM7250-AA" to "765", "SM7250-AC" to "768G", "SM7325" to "778G", "SM7325-AE" to "778G+",
        "SM7325-AF" to "782G", "SM7350" to "780G", "SM7435" to "7s Gen 2", "SM7450" to "7 Gen 1",
        "SM7475" to "7+ Gen 2", "SM7550" to "7 Gen 3", "SM7635" to "7s Gen 3", "SM7635-AC" to "7s Gen 4",
        "SM7675" to "7+ Gen 3", "SM7750" to "7 Gen 4",
        "SM8150" to "855", "SM8150-AC" to "855+", "SM8250" to "865", "SM8250-AB" to "865+",
        "SM8250-AC" to "870", "SM8350" to "888", "SM8350-AC" to "888+", "SM8425" to "8+ Gen 1 4G",
        "SM8450" to "8 Gen 1", "SM8475" to "8+ Gen 1", "SM8550" to "8 Gen 2", "SM8635" to "8s Gen 3",
        "SM8650" to "8 Gen 3", "SM8735" to "8s Gen 4", "SM8750" to "8 Elite", "SM8845" to "8 Gen 5",
        "SM8850" to "8 Elite Gen 5", "SM8950" to "8 Elite Gen 6",
        "SDM632" to "632", "SDM670" to "670", "SDM710" to "710", "SDM712" to "712",
        "SDM845" to "845", "SDM850" to "850",
    )

    /** [maker] and [model] as Android reports them; [hardware] is the fallback board name. */
    fun name(maker: String, model: String, hardware: String): String {
        val code = model.trim().uppercase().takeUnless { it == "UNKNOWN" }.orEmpty()
        val qualcomm = maker.equals("QTI", true) || maker.equals("Qualcomm", true) ||
            code.startsWith("SM") && code.getOrNull(2)?.isDigit() == true || code.startsWith("SDM") ||
            hardware.equals("qcom", true)
        if (qualcomm) {
            if (code.isEmpty()) return "Qualcomm Snapdragon"
            // "SM6375-AC" first; a suffix that is not listed falls back to the base part.
            val sales = snapdragon[code] ?: snapdragon[code.substringBefore('-')]
            return if (sales != null) "Snapdragon $sales ($code)" else "Qualcomm Snapdragon ($code)"
        }
        if (code.startsWith("MT") || maker.equals("Mediatek", true)) {
            return if (code.isEmpty()) "MediaTek" else "MediaTek $code"
        }
        val company = maker.trim().takeUnless { it.equals("unknown", true) }.orEmpty()
        return listOf(company, model.trim().takeUnless { it.equals("unknown", true) }.orEmpty())
            .filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { hardware }
    }
}
