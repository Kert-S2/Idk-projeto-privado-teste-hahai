package com.vault.app

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class CloudConfig(val keyId: String, val appKey: String, val bucket: String, val endpoint: String)

// Cliente mínimo para APIs compatíveis com S3 (Backblaze B2), com assinatura AWS Signature V4.
class S3Client(private val c: CloudConfig) {
    private val host: String =
        c.endpoint.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
    private val region: String = host.split(".").getOrElse(1) { "us-east-1" }
    private val emptyHash: String = hex(sha(ByteArray(0)))

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    private fun sha(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)

    private fun hmac(key: ByteArray, data: String): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(key, "HmacSHA256"))
        return m.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    private fun enc(s: String): String {
        val sb = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val ch = b.toInt() and 0xff
            val safe = (ch in 48..57) || (ch in 65..90) || (ch in 97..122) ||
                ch == 45 || ch == 46 || ch == 95 || ch == 126 || ch == 47
            if (safe) sb.append(ch.toChar()) else sb.append("%" + "%02X".format(ch))
        }
        return sb.toString()
    }

    private fun fileHash(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val buf = ByteArray(65536)
            while (true) {
                val n = i.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return hex(md.digest())
    }

    private fun objPath(key: String): String = "/" + enc(c.bucket) + "/" + enc(key)

    private fun open(method: String, path: String, query: String, payloadHash: String): HttpURLConnection {
        val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        val amzDate = fmt.format(Date())
        val dateStamp = amzDate.substring(0, 8)
        val canonicalHeaders = "host:" + host + "\n" +
            "x-amz-content-sha256:" + payloadHash + "\n" +
            "x-amz-date:" + amzDate + "\n"
        val signed = "host;x-amz-content-sha256;x-amz-date"
        val canonicalReq = method + "\n" + path + "\n" + query + "\n" +
            canonicalHeaders + "\n" + signed + "\n" + payloadHash
        val scope = dateStamp + "/" + region + "/s3/aws4_request"
        val sts = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n" +
            hex(sha(canonicalReq.toByteArray(Charsets.UTF_8)))
        val kDate = hmac(("AWS4" + c.appKey).toByteArray(Charsets.UTF_8), dateStamp)
        val kRegion = hmac(kDate, region)
        val kService = hmac(kRegion, "s3")
        val kSigning = hmac(kService, "aws4_request")
        val signature = hex(hmac(kSigning, sts))
        val auth = "AWS4-HMAC-SHA256 Credential=" + c.keyId + "/" + scope +
            ", SignedHeaders=" + signed + ", Signature=" + signature
        val url = URL("https://" + host + path + (if (query.isEmpty()) "" else "?$query"))
        val con = url.openConnection() as HttpURLConnection
        con.requestMethod = method
        con.connectTimeout = 20000
        con.readTimeout = 60000
        con.setRequestProperty("x-amz-date", amzDate)
        con.setRequestProperty("x-amz-content-sha256", payloadHash)
        con.setRequestProperty("Authorization", auth)
        return con
    }

    private fun check(con: HttpURLConnection) {
        val code = con.responseCode
        if (code !in 200..299) {
            val err = try {
                con.errorStream?.readBytes()?.toString(Charsets.UTF_8)?.take(300) ?: ""
            } catch (e: Exception) {
                ""
            }
            throw Exception("HTTP $code $err")
        }
    }

    fun test() {
        val con = open("GET", "/" + enc(c.bucket), "list-type=2&max-keys=1", emptyHash)
        try {
            check(con)
        } finally {
            con.disconnect()
        }
    }

    fun putBytes(key: String, data: ByteArray) {
        val con = open("PUT", objPath(key), "", hex(sha(data)))
        try {
            con.doOutput = true
            con.setFixedLengthStreamingMode(data.size)
            con.setRequestProperty("Content-Type", "application/octet-stream")
            con.outputStream.use { it.write(data) }
            check(con)
        } finally {
            con.disconnect()
        }
    }

    fun putFile(key: String, file: File) {
        val con = open("PUT", objPath(key), "", fileHash(file))
        try {
            con.doOutput = true
            con.setFixedLengthStreamingMode(file.length())
            con.setRequestProperty("Content-Type", "application/octet-stream")
            file.inputStream().use { i ->
                con.outputStream.use { o -> i.copyTo(o) }
            }
            check(con)
        } finally {
            con.disconnect()
        }
    }

    fun getBytes(key: String): ByteArray? {
        val con = open("GET", objPath(key), "", emptyHash)
        try {
            if (con.responseCode == 404) return null
            check(con)
            return con.inputStream.use { it.readBytes() }
        } finally {
            con.disconnect()
        }
    }

    fun getToFile(key: String, dest: File) {
        val con = open("GET", objPath(key), "", emptyHash)
        try {
            check(con)
            val tmp = File(dest.parentFile, dest.name + ".part")
            con.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            con.disconnect()
        }
    }

    fun delete(key: String) {
        val con = open("DELETE", objPath(key), "", emptyHash)
        try {
            check(con)
        } finally {
            con.disconnect()
        }
    }
}
