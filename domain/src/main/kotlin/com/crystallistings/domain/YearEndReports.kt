package com.crystallistings.domain

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.time.LocalDate

/** Where the share keeps year-end reports, each year's in a folder of its own: Reports/2026/. */
private const val REPORTS = "Reports"

/**
 * Year-end reports on the phone: each year's CSV and PDF summary in its own folder under [root]
 * (<root>/2026/2026-sales-and-purchases.csv and 2026-summary.pdf), made from [listings] and [purchases], and sent from
 * there to the share. A receipt goes into the PDF as [receiptImage] reads it from its file; by default only a JPEG
 * can be, and the app turns other images into one.
 */
class YearEndReports(
    private val root: File,
    private val listings: Listings,
    private val purchases: Purchases,
    private val clock: Clock,
    private val receiptImage: (File) -> Jpeg? = { Jpeg.of(it.readBytes()) },
) {
    private fun folder(year: Int) = File(root, "$year")

    private fun names(year: Int) = listOf("$year-sales-and-purchases.csv", "$year-summary.pdf")

    /**
     * Makes [year]'s report from what is on the phone now, replacing any made before, and returns its CSV and PDF. A
     * receipt that can't be read is noted in the PDF rather than stopping it.
     */
    fun make(year: Int): List<File> {
        val all = listings.all()
        val bought = purchases.all()
        val csv = yearEndCsv(all, bought, year).encodeToByteArray()
        val pdf = yearEndPdf(all, bought, year, LocalDate.now(clock), clock.zone) { purchase ->
            purchases.receiptFile(purchase)?.let { file ->
                try {
                    receiptImage(file)
                } catch (e: IOException) {
                    null
                }
            }
        }
        val folder = folder(year).apply { mkdirs() }
        return names(year).zip(listOf(csv, pdf)).map { (name, bytes) ->
            // Written beside it under a hidden name, then moved into place, so a report is never left half written.
            val file = File(folder, name)
            val coming = File(folder, ".$name")
            coming.writeBytes(bytes)
            Files.move(coming.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            file
        }
    }

    /** [year]'s report files on the phone, CSV then PDF; none if it hasn't been made. */
    fun files(year: Int): List<File> = names(year).map { File(folder(year), it) }.filter { it.isFile }

    /**
     * Sends [year]'s report to [remote], into Reports/<year>/, each file checked whole once there. Throws if anything
     * fails, and then the report is still on the phone, to be sent again; or if it hasn't been made.
     */
    fun send(year: Int, remote: RemoteFiles) {
        val files = files(year)
        if (files.isEmpty()) throw FileNotFoundException("No $year report on the phone")
        val folder = "$REPORTS/$year"
        remote.makeFolders(folder)
        files.forEach { file -> remote.put("$folder/${file.name}", file.length()) { file.inputStream() } }
    }
}
