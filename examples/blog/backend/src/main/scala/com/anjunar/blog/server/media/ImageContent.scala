package com.anjunar.blog.server.media

import java.io.ByteArrayOutputStream

import scala.util.control.NonFatal

import com.anjunar.blog.server.ApiProblems
import com.anjunar.blog.server.platform.Inflate

final case class DecodedImage(contentType: String, width: Int, height: Int, bytes: Array[Byte])

/** An uploaded image, checked and stripped (the original's `ImageContent`). The original decoded the pixels with
  * `javax.imageio` and wrote them again; on Node.js without a Java library this reads the file's structure in Scala
  * instead: a PNG's chunks with their checksums, its pixel data inflated to the size its header promises; a JPEG's
  * segments up to its end. Both keep only what draws the image: metadata (EXIF, text, comments, ICC profiles), further
  * frames and anything after the end are dropped. Limits as in the original: 5 MiB, 8000 pixels per side, 12 megapixels.
  */
object ImageContent:
  val MaxBytes            = 5 * 1024 * 1024
  val MaxPixels           = 12_000_000L
  val MaxSide             = 8000
  val AllowedTypes        = Set("image/jpeg", "image/png")
  private var decoding    = 0 // under this object's lock: requests run in parallel on the JVM

  def normalizedType(value: String): String =
    Option(value).getOrElse("").takeWhile(_ != ';').trim.toLowerCase(java.util.Locale.ROOT)

  def read(bytes: Array[Byte], declaredType: String): DecodedImage =
    val contentType = normalizedType(declaredType)
    if !AllowedTypes.contains(contentType) then ApiProblems.answer(415, "Choose a JPEG or PNG image.")
    if bytes.length > MaxBytes then ApiProblems.answer(413, "Images may be at most 5 MiB.")
    if bytes.isEmpty then ApiProblems.invalidField("coverImage", "Choose a nonempty image.")
    val admitted = synchronized { if decoding >= 2 then false else { decoding += 1; true } }
    if !admitted then
      throw new com.anjunar.scalaee.rs.WebApplicationException(
        com.anjunar.scalaee.rs.core.Response.status(429).header("Retry-After", "5").build()
      )
    try
      try if contentType == "image/png" then Png.read(bytes) else Jpeg.read(bytes)
      catch
        case e: Invalid  => ApiProblems.invalidField("coverImage", e.getMessage)
        case NonFatal(_) => ApiProblems.invalidField("coverImage", "The image could not be decoded.")
    finally synchronized { decoding -= 1 }

  private final class Invalid(message: String) extends RuntimeException(message)

  private def invalid(message: String = "The image could not be decoded."): Nothing = throw new Invalid(message)

  private def checkSize(width: Int, height: Int): Unit =
    if width < 1 || height < 1 || width > MaxSide || height > MaxSide || width.toLong * height > MaxPixels then
      invalid("Use an image up to 12 megapixels and 8000 pixels per side.")

  private def u16(b: Array[Byte], at: Int): Int = ((b(at) & 0xff) << 8) | (b(at + 1) & 0xff)
  private def u32(b: Array[Byte], at: Int): Long =
    ((b(at) & 0xffL) << 24) | ((b(at + 1) & 0xffL) << 16) | ((b(at + 2) & 0xffL) << 8) | (b(at + 3) & 0xffL)

  private object Png:
    private val Signature = Array[Byte](0x89.toByte, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a)
    private val Kept      = Set("IHDR", "PLTE", "tRNS", "gAMA", "cHRM", "sRGB", "IDAT", "IEND")

    private val crcTable: Array[Int] = Array.tabulate(256) { n =>
      var c = n
      for _ <- 0 until 8 do c = if (c & 1) != 0 then 0xedb88320 ^ (c >>> 1) else c >>> 1
      c
    }

    private def crc(b: Array[Byte], from: Int, until: Int): Long =
      var c = 0xffffffff
      var i = from
      while i < until do
        c = crcTable((c ^ b(i)) & 0xff) ^ (c >>> 8)
        i += 1
      (c ^ 0xffffffff) & 0xffffffffL

    def read(b: Array[Byte]): DecodedImage =
      if b.length < 8 || !b.take(8).sameElements(Signature) then invalid("The image does not match its content type.")
      val out       = new ByteArrayOutputStream(b.length)
      val idat      = new ByteArrayOutputStream(b.length)
      out.write(Signature)
      var at        = 8
      var header    = Option.empty[(Int, Int, Int, Int, Int)]
      var palette   = false
      var ended     = false
      var dataState = 0 // 0 before IDAT, 1 in IDAT, 2 after
      while !ended do
        if at + 12 > b.length then invalid()
        val length = u32(b, at)
        if length > b.length - at - 12 then invalid()
        val kind = new String(b.slice(at + 4, at + 8).map(_.toChar))
        if !kind.forall(_.isLetter) then invalid()
        val dataStart = at + 8
        val dataEnd   = dataStart + length.toInt
        if crc(b, at + 4, dataEnd) != u32(b, dataEnd) then invalid()
        if header.isEmpty && kind != "IHDR" then invalid()
        kind match
          case "IHDR" =>
            if header.nonEmpty || length != 13 then invalid()
            val width  = u32(b, dataStart)
            val height = u32(b, dataStart + 4)
            if width > Int.MaxValue || height > Int.MaxValue then checkSize(0, 0)
            checkSize(width.toInt, height.toInt)
            val depth     = b(dataStart + 8) & 0xff
            val color     = b(dataStart + 9) & 0xff
            val interlace = b(dataStart + 12) & 0xff
            val allowed = color match
              case 0     => Set(1, 2, 4, 8, 16)
              case 3     => Set(1, 2, 4, 8)
              case 2 | 4 | 6 => Set(8, 16)
              case _     => Set.empty[Int]
            if !allowed.contains(depth) || b(dataStart + 10) != 0 || b(dataStart + 11) != 0 || interlace > 1 then invalid()
            header = Some((width.toInt, height.toInt, depth, color, interlace))
          case "PLTE" => palette = true
          case "IDAT" =>
            if dataState == 2 then invalid()
            dataState = 1
            idat.write(b, dataStart, length.toInt)
          case "IEND" => ended = true
          case _ =>
            if kind.head.isUpper then invalid() // an unknown critical chunk
        if kind != "IDAT" && dataState == 1 then dataState = 2
        if Kept.contains(kind) then out.write(b, at, 12 + length.toInt)
        at = dataEnd + 4
      val (width, height, depth, color, interlace) = header.getOrElse(invalid())
      if dataState == 0 || (color == 3 && !palette) then invalid()
      val expected = rawSize(width, height, depth, color, interlace)
      val inflated =
        try Inflate(idat.toByteArray, expected + 1)
        catch case _: Throwable => invalid()
      if inflated.length != expected then invalid()
      DecodedImage("image/png", width, height, out.toByteArray)

    /** The bytes of the filtered rows: each row a filter byte and its samples, per Adam7 pass when interlaced. */
    private def rawSize(width: Int, height: Int, depth: Int, color: Int, interlace: Int): Long =
      val channels = color match
        case 0 | 3 => 1
        case 2     => 3
        case 4     => 2
        case _     => 4
      def rows(w: Long, h: Long): Long = if w == 0 || h == 0 then 0 else h * (1 + (w * channels * depth + 7) / 8)
      if interlace == 0 then rows(width, height)
      else
        val passes = Seq((0, 0, 8, 8), (4, 0, 8, 8), (0, 4, 4, 8), (2, 0, 4, 4), (0, 2, 2, 4), (1, 0, 2, 2), (0, 1, 1, 2))
        passes.map { (x0, y0, dx, dy) =>
          rows(math.max(0, (width - x0 + dx - 1) / dx), math.max(0, (height - y0 + dy - 1) / dy))
        }.sum

  private object Jpeg:
    def read(b: Array[Byte]): DecodedImage =
      if b.length < 4 || (b(0) & 0xff) != 0xff || (b(1) & 0xff) != 0xd8 then
        invalid("The image does not match its content type.")
      val out   = new ByteArrayOutputStream(b.length)
      out.write(b, 0, 2)
      var at    = 2
      var size  = Option.empty[(Int, Int)]
      var scans = 0
      var ended = false
      while !ended do
        if at + 2 > b.length || (b(at) & 0xff) != 0xff then invalid()
        while at < b.length && (b(at) & 0xff) == 0xff && at + 1 < b.length && (b(at + 1) & 0xff) == 0xff do at += 1
        val marker = b(at + 1) & 0xff
        if marker == 0xd9 then
          out.write(b, at, 2)
          ended = true
        else
          if at + 4 > b.length then invalid()
          val length = u16(b, at + 2)
          if length < 2 || at + 2 + length > b.length then invalid()
          val segmentEnd = at + 2 + length
          marker match
            case 0xc0 | 0xc1 | 0xc2 =>
              if size.nonEmpty || length < 8 then invalid()
              val height = u16(b, at + 5)
              val width  = u16(b, at + 7)
              checkSize(width, height)
              size = Some((width, height))
              out.write(b, at, 2 + length)
            case 0xc3 | 0xc5 | 0xc6 | 0xc7 | 0xc9 | 0xca | 0xcb | 0xcd | 0xce | 0xcf =>
              invalid("Use a baseline or progressive JPEG.")
            case 0xc4 | 0xdb | 0xdd => out.write(b, at, 2 + length)
            case 0xe0 if length >= 7 && new String(b.slice(at + 4, at + 9).map(_.toChar)) == "JFIF\u0000" =>
              out.write(b, at, 2 + length)
            case 0xee => out.write(b, at, 2 + length) // Adobe: how the colours are transformed
            case 0xda =>
              if size.isEmpty then invalid()
              scans += 1
              var end = segmentEnd
              // The entropy-coded data runs to the next marker that is neither a stuffed byte nor a restart.
              while end + 1 < b.length && !((b(end) & 0xff) == 0xff && {
                  val next = b(end + 1) & 0xff
                  next != 0x00 && !(next >= 0xd0 && next <= 0xd7) && next != 0xff
                })
              do end += 1
              if end + 1 >= b.length then invalid()
              out.write(b, at, end - at)
              at = end
            case m if m >= 0xe0 && m <= 0xef => () // metadata: EXIF, XMP, ICC and the like
            case 0xfe                        => () // a comment
            case 0xdc | 0xdf                 => out.write(b, at, 2 + length)
            case _                           => invalid()
          if marker != 0xda then at = segmentEnd
      val (width, height) = size.getOrElse(invalid())
      if scans == 0 then invalid()
      DecodedImage("image/jpeg", width, height, out.toByteArray)
