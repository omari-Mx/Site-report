package com.omari.sitereport.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.MasterProject
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.data.repository.LocalDataSnapshot
import com.omari.sitereport.data.repository.SiteReportRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val BACKUP_PREFS_NAME = "sitereport_backup_prefs"
private const val KEY_LAST_BACKUP_TS = "last_backup_timestamp"
private const val KEY_LAST_BACKUP_DEST = "last_backup_destination"
private const val MANIFEST_ENTRY = "manifest.json"
private const val MEDIA_SITE_PHOTOS_PREFIX = "media/site_photos/"
private const val MEDIA_COMPANY_ASSETS_PREFIX = "media/company_assets/"
private const val MEDIA_PROJECT_PLANS_PREFIX = "media/project_plans/"
private const val BACKUP_SCHEMA_VERSION = 3
private const val GOOGLE_DRIVE_PACKAGE = "com.google.android.apps.docs"

data class StorageSummary(
    val masterProjectCount: Int = 0,
    val projectCount: Int = 0,
    val observationCount: Int = 0,
    val mediaFileCount: Int = 0,
    val totalBytes: Long = 0L,
    val lastBackupTimestamp: Long = 0L,
    val lastBackupDestination: String = ""
)

data class BackupExportResult(
    val masterProjectCount: Int,
    val projectCount: Int,
    val observationCount: Int,
    val mediaFileCount: Int,
    val sizeBytes: Long
)

data class ShareableBackupPackage(
    val uri: Uri,
    val fileName: String,
    val result: BackupExportResult
)

data class BackupRestoreResult(
    val restoredMasterProjects: Int,
    val restoredProjects: Int,
    val restoredObservations: Int,
    val restoredMediaFiles: Int,
    val restoredCompanyProfile: Boolean
)

object LocalBackupManager {

    fun suggestedBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        return "SiteReport_Backup_$stamp.zip"
    }

    suspend fun computeStorageSummary(
        context: Context,
        repository: SiteReportRepository
    ): StorageSummary = withContext(Dispatchers.IO) {
        val snapshot = repository.loadFullSnapshot()
        val sitePhotosDir = File(context.filesDir, "site_photos")
        val companyAssetsDir = File(context.filesDir, "company_assets")
        val projectPlansDir = File(context.filesDir, "project_plans")
        val photoFiles = sitePhotosDir.listFiles()?.filter { it.isFile }.orEmpty()
        val logoFiles = companyAssetsDir.listFiles()?.filter { it.isFile }.orEmpty()
        val planFiles = projectPlansDir.listFiles()?.filter { it.isFile }.orEmpty()

        val mediaBytes = (photoFiles + logoFiles + planFiles).sumOf { it.length() }
        val dbFile = context.getDatabasePath("sitereport_local.db")
        val dbBytes = listOf(
            dbFile,
            File("${dbFile.path}-wal"),
            File("${dbFile.path}-shm")
        ).filter { it.exists() }.sumOf { it.length() }

        val prefs = context.getSharedPreferences(BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
        StorageSummary(
            masterProjectCount = snapshot.masterProjects.size,
            projectCount = snapshot.projects.size,
            observationCount = snapshot.observations.size,
            mediaFileCount = photoFiles.size + logoFiles.size + planFiles.size,
            totalBytes = mediaBytes + dbBytes,
            lastBackupTimestamp = prefs.getLong(KEY_LAST_BACKUP_TS, 0L),
            lastBackupDestination = prefs.getString(KEY_LAST_BACKUP_DEST, "").orEmpty()
        )
    }

    suspend fun exportBackupToUri(
        context: Context,
        destinationUri: Uri,
        repository: SiteReportRepository,
        destinationLabel: String = "Google Drive / Device Storage"
    ): BackupExportResult = withContext(Dispatchers.IO) {
        val snapshot = repository.loadFullSnapshot()
        val outputStream = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Could not open selected destination for writing.")

        val result = outputStream.use { stream ->
            writeBackupZip(stream, snapshot)
        }
        recordLastBackup(context, destinationLabel)
        result
    }

    suspend fun createShareableBackupZip(
        context: Context,
        repository: SiteReportRepository
    ): ShareableBackupPackage = withContext(Dispatchers.IO) {
        val snapshot = repository.loadFullSnapshot()
        val backupDir = File(context.cacheDir, "backups").apply {
            if (!exists()) mkdirs()
        }
        backupDir.listFiles()?.forEach { old -> runCatching { old.delete() } }

        val fileName = suggestedBackupFileName()
        val targetFile = File(backupDir, fileName)
        val result = FileOutputStream(targetFile).use { fos ->
            writeBackupZip(fos, snapshot)
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
        recordLastBackup(context, "Google Drive / Share")
        ShareableBackupPackage(
            uri = uri,
            fileName = fileName,
            result = result
        )
    }

    fun buildShareBackupIntent(
        fileUri: Uri,
        title: String,
        chooserTitle: String = "Export / Share Backup Archive"
    ): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, fileUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle)
    }

    fun buildGoogleDriveUploadIntent(
        context: Context,
        fileUri: Uri,
        mimeType: String,
        title: String
    ): Intent {
        val baseSendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, fileUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val driveTargeted = Intent(baseSendIntent).apply {
            setPackage(GOOGLE_DRIVE_PACKAGE)
        }
        return if (driveTargeted.resolveActivity(context.packageManager) != null) {
            driveTargeted
        } else {
            Intent.createChooser(baseSendIntent, "Save to Google Drive or Storage")
        }
    }

    suspend fun copyFileToUri(
        context: Context,
        sourceFile: File,
        destinationUri: Uri
    ) = withContext(Dispatchers.IO) {
        require(sourceFile.exists() && sourceFile.length() > 0L) {
            "Generated report file is no longer available."
        }
        val out = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Could not open destination location.")
        out.use { output ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(output)
            }
        }
    }

    suspend fun restoreBackupFromUri(
        context: Context,
        sourceUri: Uri,
        repository: SiteReportRepository
    ): BackupRestoreResult = withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Could not open the selected backup file.")

        val sitePhotosDir = File(context.filesDir, "site_photos").apply { if (!exists()) mkdirs() }
        val companyAssetsDir = File(context.filesDir, "company_assets").apply { if (!exists()) mkdirs() }
        val projectPlansDir = File(context.filesDir, "project_plans").apply { if (!exists()) mkdirs() }

        var manifestJsonText: String? = null
        val extractedMediaMap = mutableMapOf<String, String>()

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory && !name.contains("..")) {
                    when {
                        name == MANIFEST_ENTRY -> {
                            val baos = ByteArrayOutputStream()
                            zis.copyTo(baos)
                            manifestJsonText = baos.toString(Charsets.UTF_8.name())
                        }
                        name.startsWith(MEDIA_SITE_PHOTOS_PREFIX) -> {
                            val fileName = name.removePrefix(MEDIA_SITE_PHOTOS_PREFIX)
                                .substringAfterLast('/')
                            if (fileName.isNotBlank()) {
                                val outFile = File(sitePhotosDir, fileName)
                                if (outFile.canonicalPath.startsWith(sitePhotosDir.canonicalPath)) {
                                    FileOutputStream(outFile).use { zis.copyTo(it) }
                                    extractedMediaMap[name] = outFile.absolutePath
                                }
                            }
                        }
                        name.startsWith(MEDIA_COMPANY_ASSETS_PREFIX) -> {
                            val fileName = name.removePrefix(MEDIA_COMPANY_ASSETS_PREFIX)
                                .substringAfterLast('/')
                            if (fileName.isNotBlank()) {
                                val outFile = File(companyAssetsDir, fileName)
                                if (outFile.canonicalPath.startsWith(companyAssetsDir.canonicalPath)) {
                                    FileOutputStream(outFile).use { zis.copyTo(it) }
                                    extractedMediaMap[name] = outFile.absolutePath
                                }
                            }
                        }
                        name.startsWith(MEDIA_PROJECT_PLANS_PREFIX) -> {
                            val fileName = name.removePrefix(MEDIA_PROJECT_PLANS_PREFIX)
                                .substringAfterLast('/')
                            if (fileName.isNotBlank()) {
                                val outFile = File(projectPlansDir, fileName)
                                if (outFile.canonicalPath.startsWith(projectPlansDir.canonicalPath)) {
                                    FileOutputStream(outFile).use { zis.copyTo(it) }
                                    extractedMediaMap[name] = outFile.absolutePath
                                }
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val rawManifest = manifestJsonText
            ?: throw IllegalArgumentException("Invalid backup archive: manifest.json not found.")
        val root = JSONObject(rawManifest)
        val snapshot = parseManifestJson(root, extractedMediaMap)

        repository.restoreSnapshot(snapshot).getOrThrow()

        BackupRestoreResult(
            restoredMasterProjects = snapshot.masterProjects.size.takeIf { it > 0 } ?: snapshot.projects.size,
            restoredProjects = snapshot.projects.size,
            restoredObservations = snapshot.observations.size,
            restoredMediaFiles = extractedMediaMap.size,
            restoredCompanyProfile = snapshot.companyProfile != null
        )
    }

    private fun writeBackupZip(
        outputStream: OutputStream,
        snapshot: LocalDataSnapshot
    ): BackupExportResult {
        val countingStream = CountingOutputStream(BufferedOutputStream(outputStream))
        val mediaEntries = linkedMapOf<String, File>()

        val logoArchivePath = snapshot.companyProfile?.logoLocalPath?.takeIf { it.isNotBlank() }?.let { path ->
            val file = File(path)
            if (file.exists() && file.isFile) {
                val entryName = "$MEDIA_COMPANY_ASSETS_PREFIX${file.name}"
                mediaEntries[entryName] = file
                entryName
            } else {
                ""
            }
        }.orEmpty()

        val projectLogoArchiveMap = mutableMapOf<String, String>()
        snapshot.masterProjects.forEach { mp ->
            if (!mp.useGlobalCompanyProfile && mp.customLogoLocalPath.isNotBlank()) {
                val file = File(mp.customLogoLocalPath)
                if (file.exists() && file.isFile) {
                    val entryName = "$MEDIA_COMPANY_ASSETS_PREFIX${file.name}"
                    mediaEntries[entryName] = file
                    projectLogoArchiveMap[mp.id] = entryName
                }
            }
        }

        val planArchiveMap = mutableMapOf<String, String>()
        snapshot.plans.forEach { plan ->
            if (plan.pdfLocalPath.isNotBlank()) {
                val file = File(plan.pdfLocalPath)
                if (file.exists() && file.isFile) {
                    val entryName = "$MEDIA_PROJECT_PLANS_PREFIX${file.name}"
                    mediaEntries[entryName] = file
                    planArchiveMap[plan.id] = entryName
                }
            }
        }

        val obsPhotoArchiveMap = mutableMapOf<String, String>()
        snapshot.observations.forEach { obs ->
            if (obs.photoLocalPath.isNotBlank()) {
                val file = File(obs.photoLocalPath)
                if (file.exists() && file.isFile) {
                    val entryName = "$MEDIA_SITE_PHOTOS_PREFIX${file.name}"
                    mediaEntries[entryName] = file
                    obsPhotoArchiveMap[obs.id] = entryName
                }
            }
        }

        val manifestJson = buildManifestJson(
            snapshot = snapshot,
            logoArchivePath = logoArchivePath,
            projectLogoArchiveMap = projectLogoArchiveMap,
            planArchiveMap = planArchiveMap,
            obsPhotoArchiveMap = obsPhotoArchiveMap
        ).toString(2).toByteArray(Charsets.UTF_8)

        ZipOutputStream(countingStream).use { zos ->
            zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zos.write(manifestJson)
            zos.closeEntry()

            mediaEntries.forEach { (entryName, file) ->
                zos.putNextEntry(ZipEntry(entryName))
                FileInputStream(file).use { fis -> fis.copyTo(zos) }
                zos.closeEntry()
            }
        }

        return BackupExportResult(
            masterProjectCount = snapshot.masterProjects.size,
            projectCount = snapshot.projects.size,
            observationCount = snapshot.observations.size,
            mediaFileCount = mediaEntries.size,
            sizeBytes = countingStream.bytesWritten
        )
    }

    private fun buildManifestJson(
        snapshot: LocalDataSnapshot,
        logoArchivePath: String,
        projectLogoArchiveMap: Map<String, String>,
        planArchiveMap: Map<String, String>,
        obsPhotoArchiveMap: Map<String, String>
    ): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", BACKUP_SCHEMA_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        snapshot.companyProfile?.let { profile ->
            val pJson = JSONObject().apply {
                put("companyName", profile.companyName)
                put("tagline", profile.tagline)
                put("inspectorName", profile.inspectorName)
                put("inspectorTitle", profile.inspectorTitle)
                put("contactEmail", profile.contactEmail)
                put("contactPhone", profile.contactPhone)
                put("address", profile.address)
                put("logoArchivePath", logoArchivePath)
                put("logoBase64", profile.logoBase64)
                put("signatureBase64", profile.signatureBase64)
                put("brandColorHex", profile.brandColorHex)
                put("createdAt", profile.createdAt)
                put("updatedAt", profile.updatedAt)
            }
            root.put("companyProfile", pJson)
        }

        val masterArray = JSONArray()
        snapshot.masterProjects.forEach { mp ->
            masterArray.put(
                JSONObject().apply {
                    put("id", mp.id)
                    put("name", mp.name)
                    put("projectCode", mp.projectCode)
                    put("clientName", mp.clientName)
                    put("clientContactName", mp.clientContactName)
                    put("clientEmail", mp.clientEmail)
                    put("clientPhone", mp.clientPhone)
                    put("siteAddress", mp.siteAddress)
                    put("defaultInspectorName", mp.defaultInspectorName)
                    put("description", mp.description)
                    put("useGlobalCompanyProfile", mp.useGlobalCompanyProfile)
                    put("customCompanyName", mp.customCompanyName)
                    put("customCompanyTagline", mp.customCompanyTagline)
                    put("customInspectorName", mp.customInspectorName)
                    put("customInspectorTitle", mp.customInspectorTitle)
                    put("customContactEmail", mp.customContactEmail)
                    put("customContactPhone", mp.customContactPhone)
                    put("customCompanyAddress", mp.customCompanyAddress)
                    put("customLogoArchivePath", projectLogoArchiveMap[mp.id].orEmpty())
                    put("customLogoBase64", mp.customLogoBase64)
                    put("customSignatureBase64", mp.customSignatureBase64)
                    put("customBrandColorHex", mp.customBrandColorHex)
                    put("createdAt", mp.createdAt)
                    put("updatedAt", mp.updatedAt)
                }
            )
        }
        root.put("masterProjects", masterArray)

        val intervenantsArray = JSONArray()
        snapshot.intervenants.forEach { iv ->
            intervenantsArray.put(
                JSONObject().apply {
                    put("id", iv.id)
                    put("masterProjectId", iv.masterProjectId)
                    put("name", iv.name)
                    put("roleOrLot", iv.roleOrLot)
                    put("company", iv.company)
                    put("email", iv.email)
                    put("phone", iv.phone)
                    put("sortOrder", iv.sortOrder)
                }
            )
        }
        root.put("intervenants", intervenantsArray)

        val plansArray = JSONArray()
        snapshot.plans.forEach { plan ->
            plansArray.put(
                JSONObject().apply {
                    put("id", plan.id)
                    put("masterProjectId", plan.masterProjectId)
                    put("title", plan.title)
                    put("pdfArchivePath", planArchiveMap[plan.id].orEmpty())
                    put("pageCount", plan.pageCount)
                    put("createdAt", plan.createdAt)
                    put("updatedAt", plan.updatedAt)
                }
            )
        }
        root.put("projectPlans", plansArray)

        val projectsArray = JSONArray()
        snapshot.projects.forEach { proj ->
            projectsArray.put(
                JSONObject().apply {
                    put("id", proj.id)
                    put("masterProjectId", proj.masterProjectId)
                    put("visitNumber", proj.visitNumber)
                    put("visitTitle", proj.visitTitle)
                    put("projectName", proj.projectName)
                    put("projectCode", proj.projectCode)
                    put("clientName", proj.clientName)
                    put("clientContactName", proj.clientContactName)
                    put("clientEmail", proj.clientEmail)
                    put("clientPhone", proj.clientPhone)
                    put("siteAddress", proj.siteAddress)
                    put("visitDate", proj.visitDate)
                    put("inspectorName", proj.inspectorName)
                    put("weatherConditions", proj.weatherConditions)
                    put("status", proj.status)
                    put("executiveSummary", proj.executiveSummary)
                    put("observationCount", proj.observationCount)
                    put("attendeeIntervenantIds", JSONArray(proj.attendeeIntervenantIds))
                    put("createdAt", proj.createdAt)
                    put("updatedAt", proj.updatedAt)
                }
            )
        }
        root.put("projects", projectsArray)

        val observationsArray = JSONArray()
        snapshot.observations.forEach { obs ->
            observationsArray.put(
                JSONObject().apply {
                    put("id", obs.id)
                    put("projectId", obs.projectId)
                    put("title", obs.title)
                    put("locationZone", obs.locationZone)
                    put("category", obs.category)
                    put("severity", obs.severity)
                    put("visaStatus", obs.visaStatus)
                    put("subject", obs.subject)
                    put("resolutionStatus", obs.resolutionStatus)
                    put("assignedTo", obs.assignedTo)
                    put("dueDate", obs.dueDate)
                    put("rawComment", obs.rawComment)
                    put("professionalComment", obs.professionalComment)
                    put("recommendedAction", obs.recommendedAction)
                    put("photoArchivePath", obsPhotoArchiveMap[obs.id].orEmpty())
                    put("photoBase64", obs.photoBase64)
                    put("planId", obs.planId)
                    put("planPageIndex", obs.planPageIndex)
                    put("planPinX", obs.planPinX.toDouble())
                    put("planPinY", obs.planPinY.toDouble())
                    put("sortOrder", obs.sortOrder)
                    put("createdAt", obs.createdAt)
                    put("updatedAt", obs.updatedAt)
                }
            )
        }
        root.put("observations", observationsArray)

        return root
    }

    private fun parseManifestJson(
        root: JSONObject,
        extractedMediaMap: Map<String, String>
    ): LocalDataSnapshot {
        val profile = root.optJSONObject("companyProfile")?.let { pJson ->
            val archivePath = pJson.optString("logoArchivePath", "")
            CompanyProfile(
                companyName = pJson.optString("companyName", ""),
                tagline = pJson.optString("tagline", ""),
                inspectorName = pJson.optString("inspectorName", ""),
                inspectorTitle = pJson.optString("inspectorTitle", ""),
                contactEmail = pJson.optString("contactEmail", ""),
                contactPhone = pJson.optString("contactPhone", ""),
                address = pJson.optString("address", ""),
                logoLocalPath = extractedMediaMap[archivePath].orEmpty(),
                logoBase64 = pJson.optString("logoBase64", ""),
                signatureBase64 = pJson.optString("signatureBase64", ""),
                brandColorHex = pJson.optString("brandColorHex", "#1E3A5F"),
                createdAt = pJson.optLong("createdAt", 0L),
                updatedAt = pJson.optLong("updatedAt", 0L)
            )
        }

        val masterProjects = mutableListOf<MasterProject>()
        val masterArray = root.optJSONArray("masterProjects")
        if (masterArray != null) {
            for (i in 0 until masterArray.length()) {
                val obj = masterArray.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val name = obj.optString("name", "").trim()
                if (id.isNotBlank() && name.isNotBlank()) {
                    val customLogoPath = obj.optString("customLogoArchivePath", "")
                    masterProjects.add(
                        MasterProject(
                            id = id,
                            name = name,
                            projectCode = obj.optString("projectCode", ""),
                            clientName = obj.optString("clientName", ""),
                            clientContactName = obj.optString("clientContactName", ""),
                            clientEmail = obj.optString("clientEmail", ""),
                            clientPhone = obj.optString("clientPhone", ""),
                            siteAddress = obj.optString("siteAddress", ""),
                            defaultInspectorName = obj.optString("defaultInspectorName", ""),
                            description = obj.optString("description", ""),
                            useGlobalCompanyProfile = obj.optBoolean("useGlobalCompanyProfile", true),
                            customCompanyName = obj.optString("customCompanyName", ""),
                            customCompanyTagline = obj.optString("customCompanyTagline", ""),
                            customInspectorName = obj.optString("customInspectorName", ""),
                            customInspectorTitle = obj.optString("customInspectorTitle", ""),
                            customContactEmail = obj.optString("customContactEmail", ""),
                            customContactPhone = obj.optString("customContactPhone", ""),
                            customCompanyAddress = obj.optString("customCompanyAddress", ""),
                            customLogoLocalPath = extractedMediaMap[customLogoPath].orEmpty(),
                            customLogoBase64 = obj.optString("customLogoBase64", ""),
                            customSignatureBase64 = obj.optString("customSignatureBase64", ""),
                            customBrandColorHex = obj.optString("customBrandColorHex", "#1E3A5F"),
                            createdAt = obj.optLong("createdAt", 0L),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }

        val intervenants = mutableListOf<ProjectIntervenant>()
        val ivArray = root.optJSONArray("intervenants")
        if (ivArray != null) {
            for (i in 0 until ivArray.length()) {
                val obj = ivArray.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val masterId = obj.optString("masterProjectId", "").trim()
                if (id.isNotBlank() && masterId.isNotBlank()) {
                    intervenants.add(
                        ProjectIntervenant(
                            id = id,
                            masterProjectId = masterId,
                            name = obj.optString("name", ""),
                            roleOrLot = obj.optString("roleOrLot", ""),
                            company = obj.optString("company", ""),
                            email = obj.optString("email", ""),
                            phone = obj.optString("phone", ""),
                            sortOrder = obj.optLong("sortOrder", i.toLong())
                        )
                    )
                }
            }
        }

        val projects = mutableListOf<SiteProject>()
        val projectsArray = root.optJSONArray("projects")
        if (projectsArray != null) {
            for (i in 0 until projectsArray.length()) {
                val obj = projectsArray.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val name = obj.optString("projectName", "").trim()
                if (id.isNotBlank() && name.isNotBlank()) {
                    val attendeeArr = obj.optJSONArray("attendeeIntervenantIds")
                    val attendeeIds = buildList {
                        if (attendeeArr != null) {
                            for (j in 0 until attendeeArr.length()) {
                                attendeeArr.optString(j)?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                    projects.add(
                        SiteProject(
                            id = id,
                            masterProjectId = obj.optString("masterProjectId", ""),
                            visitNumber = obj.optInt("visitNumber", 1).coerceAtLeast(1),
                            visitTitle = obj.optString("visitTitle", ""),
                            projectName = name,
                            projectCode = obj.optString("projectCode", ""),
                            clientName = obj.optString("clientName", ""),
                            clientContactName = obj.optString("clientContactName", ""),
                            clientEmail = obj.optString("clientEmail", ""),
                            clientPhone = obj.optString("clientPhone", ""),
                            siteAddress = obj.optString("siteAddress", ""),
                            visitDate = obj.optString("visitDate", ""),
                            inspectorName = obj.optString("inspectorName", ""),
                            weatherConditions = obj.optString("weatherConditions", ""),
                            status = obj.optString("status", "IN_PROGRESS"),
                            executiveSummary = obj.optString("executiveSummary", ""),
                            observationCount = obj.optLong("observationCount", 0L),
                            attendeeIntervenantIds = attendeeIds,
                            createdAt = obj.optLong("createdAt", 0L),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }

        val plans = mutableListOf<ProjectPlan>()
        val plansArray = root.optJSONArray("projectPlans")
        if (plansArray != null) {
            for (i in 0 until plansArray.length()) {
                val obj = plansArray.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val masterId = obj.optString("masterProjectId", "").trim()
                val archivePath = obj.optString("pdfArchivePath", "")
                val extractedPath = extractedMediaMap[archivePath].orEmpty()
                if (id.isNotBlank() && masterId.isNotBlank() && extractedPath.isNotBlank()) {
                    plans.add(
                        ProjectPlan(
                            id = id,
                            masterProjectId = masterId,
                            title = obj.optString("title", "Plan PDF"),
                            pdfLocalPath = extractedPath,
                            pageCount = obj.optInt("pageCount", 1).coerceAtLeast(1),
                            createdAt = obj.optLong("createdAt", 0L),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }

        val observations = mutableListOf<SiteObservation>()
        val obsArray = root.optJSONArray("observations")
        if (obsArray != null) {
            for (i in 0 until obsArray.length()) {
                val obj = obsArray.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val projectId = obj.optString("projectId", "").trim()
                val title = obj.optString("title", "").trim()
                if (id.isNotBlank() && projectId.isNotBlank() && title.isNotBlank()) {
                    val archivePath = obj.optString("photoArchivePath", "")
                    observations.add(
                        SiteObservation(
                            id = id,
                            projectId = projectId,
                            title = title,
                            locationZone = obj.optString("locationZone", ""),
                            category = obj.optString("category", "GENERAL"),
                            severity = obj.optString("severity", "MEDIUM"),
                            visaStatus = obj.optString("visaStatus", "VO"),
                            subject = obj.optString("subject", ""),
                            resolutionStatus = obj.optString("resolutionStatus", "OPEN"),
                            assignedTo = obj.optString("assignedTo", ""),
                            dueDate = obj.optString("dueDate", ""),
                            rawComment = obj.optString("rawComment", ""),
                            professionalComment = obj.optString("professionalComment", ""),
                            recommendedAction = obj.optString("recommendedAction", ""),
                            photoLocalPath = extractedMediaMap[archivePath].orEmpty(),
                            photoBase64 = obj.optString("photoBase64", ""),
                            planId = obj.optString("planId", ""),
                            planPageIndex = obj.optInt("planPageIndex", 0).coerceAtLeast(0),
                            planPinX = obj.optDouble("planPinX", -1.0).toFloat(),
                            planPinY = obj.optDouble("planPinY", -1.0).toFloat(),
                            sortOrder = obj.optLong("sortOrder", i.toLong()),
                            createdAt = obj.optLong("createdAt", 0L),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }

        return LocalDataSnapshot(
            companyProfile = profile,
            masterProjects = masterProjects,
            intervenants = intervenants,
            plans = plans,
            projects = projects,
            observations = observations
        )
    }

    private fun recordLastBackup(context: Context, destination: String) {
        context.getSharedPreferences(BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_BACKUP_TS, System.currentTimeMillis())
            .putString(KEY_LAST_BACKUP_DEST, destination)
            .apply()
    }

    private class CountingOutputStream(
        private val delegate: OutputStream
    ) : OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            delegate.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            bytesWritten += len
        }

        override fun flush() = delegate.flush()
        override fun close() = delegate.close()
    }
}
