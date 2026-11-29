package io.taig.data.circe

import io.circe.Json
import io.circe.JsonNumber
import io.taig.data.Data
import zio.test.*

object NumberConversionSpec extends ZIOSpecDefault:
  private def number(value: String): Json = Json.fromJsonNumber(JsonNumber.fromString(value).get)

  private def isFloat(data: Data): Boolean = data match
    case _: Float => true
    case _        => false

  private val finiteDoubles: Gen[Any, Double] =
    Gen.long.map(java.lang.Double.longBitsToDouble).filter(value => !value.isNaN && !value.isInfinite)

  def spec = suite("Json.toData number conversion")(
    test("decimal numbers survive a round trip through Data") {
      val examples = List(
        "52.390569",
        "0.1",
        "-0.1",
        "1e-7",
        "1.7976931348623157e308",
        "4.9e-324",
        "1.0",
        "1.50",
        "52.39",
        "10000000000000000000",
        "0.12345678901234567890123456789",
        "123456789012345678901234567890.123456789"
      )

      assertTrue(examples.map(number).forall(json => json.toData.toJson == json))
    },
    test("integers keep converting to Int, Long and BigInteger") {
      assertTrue(
        number("1").toData == 1,
        number("-1").toData == -1,
        number("3000000000").toData == 3000000000L,
        number("123456789012345678901234567890").toData == new java.math.BigInteger("123456789012345678901234567890")
      )
    },
    // On Scala.js a Float is indistinguishable from a Double at runtime
    test("a JSON number never converts to Float") {
      val examples = List("52.390569", "0.1", "1.5", "1e-7", "3.4028235e38")
      assertTrue(examples.map(number).map(_.toData).forall(data => !isFloat(data)))
    } @@ TestAspect.jvmOnly,
    test("every finite Double survives a round trip through Data")(check(finiteDoubles) { value =>
      val json = Json.fromDoubleOrNull(value)
      assertTrue(json.toData.toJson == json)
    }),
    test("every Double of a realistic magnitude survives a round trip through Data")(
      check(Gen.double(-1000.0, 1000.0)) { value =>
        val json = Json.fromDoubleOrNull(value)
        assertTrue(json.toData.toJson == json)
      }
    ),
    test("every Float survives a round trip through Data, as the Double it is exactly")(
      check(Gen.int.map(java.lang.Float.intBitsToFloat).filter(value => !value.isNaN && !value.isInfinite)) { value =>
        val json = Json.fromBigDecimal(BigDecimal(value.toDouble))
        assertTrue(json.toData.toJson == json)
      }
    ),
    test("every decimal survives a round trip through Data, however many digits it has")(
      check(Gen.bigDecimal(BigDecimal("-1e30"), BigDecimal("1e30")), Gen.int(0, 40)) { (value, scale) =>
        val json = Json.fromBigDecimal(value.setScale(scale, BigDecimal.RoundingMode.HALF_UP))
        assertTrue(json.toData.toJson == json)
      }
    ),
    test("a number too large to represent exactly falls back to the nearest Double, which may be Infinity") {
      // Exponent overflows Int, defeating Int/Long/exact finite Double/BigInt (2^18-digit
      // limit)/BigDecimal (Int-scale limit). Infinity is then the correct "nearest Double" answer.
      val huge = JsonNumber.fromString("1e9999999999").get
      val data = Json.fromJsonNumber(huge).toData
      assertTrue(data == Double.PositiveInfinity)
    }
  )
