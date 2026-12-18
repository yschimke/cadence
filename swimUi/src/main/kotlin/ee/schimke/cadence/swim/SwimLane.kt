@file:Suppress("RestrictedApi", "RestrictedApiAndroidX")

package ee.schimke.cadence.swim

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ee.schimke.composeai.rccreation.compose.layout.RemoteCanvas
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.layout.RemoteOffset
import ee.schimke.composeai.rccreation.compose.layout.RemoteSize
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteInt
import ee.schimke.composeai.rccreation.compose.state.RemotePaint
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.copySign
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.min
import ee.schimke.composeai.rccreation.compose.state.rb
import ee.schimke.composeai.rccreation.compose.state.rc
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.ri
import ee.schimke.composeai.rccreation.compose.state.selectIfLt
import ee.schimke.composeai.rccreation.compose.state.sin
import ee.schimke.composeai.rccreation.compose.state.toRad

/**
 * A linear progress indicator as a pool lane: a small swimmer swims [SwimLap.progress] of the way
 * along it, leaving a wake behind.
 *
 * Odd laps swim left to right, even laps right to left, and the wake changes colour with the lap so
 * the two are told apart at a glance. A lap that has only just begun ([SwimLap.isTurning]) opens
 * with a flip turn at the wall and a streamlined push off, played once when the document loads.
 *
 * [progressPerSecond] lets the player keep swimming without a new capture: pass `1 / duration` of
 * something that is actually progressing (a playing track), or 0 when nothing is moving. Progress
 * stops at the far wall.
 */
@Composable
@RemoteComposable
fun SwimLaneProgress(
  lap: SwimLap,
  modifier: RemoteModifier = RemoteModifier,
  colors: LaneColors = LaneColors.Pool,
  progressPerSecond: Float = 0f,
  clock: RemoteFloat = LocalSwimClock.current,
) {
  val start = LocalSwimClockStart.current
  RemoteCanvas(modifier) {
    // Seconds since capture: the turn plays once, and progress keeps pace from there.
    val elapsed = clock.secondsSince(start)
    val progress =
      if (progressPerSecond > 0f) min(elapsed * progressPerSecond + lap.progress, 1f.rf)
      else lap.progress.rf
    val wake = (if (lap.isOdd) colors.oddWake else colors.evenWake).copy(alpha = WakeAlpha)
    if (lap.isTurning) {
      val glide = glideFraction(elapsed)
      drawLane(
        colors = colors,
        direction = lap.direction.toFloat().rf,
        position = progress * easeOut(glide),
        wake = wake.rc,
        turnClock = elapsed,
        strokeClock = clock,
      )
    } else {
      drawLane(
        colors = colors,
        direction = lap.direction.toFloat().rf,
        position = progress,
        wake = wake.rc,
        turnClock = null,
        strokeClock = clock,
      )
    }
  }
}

/**
 * One lap as a progress bar whose [progress] (0 at the start wall, 1 at the far one) is a value of
 * the document: a named value a host or a template's instantiation fills in, so one captured
 * document serves any progress. Always swum left to right, with no turn.
 */
@Composable
@RemoteComposable
fun SwimLaneProgress(
  progress: RemoteFloat,
  modifier: RemoteModifier = RemoteModifier,
  colors: LaneColors = LaneColors.Pool,
  clock: RemoteFloat = LocalSwimClock.current,
  /**
   * The lane's height in pixels when the caller knows it, so the drawing doesn't read the canvas's
   * measured height. Pass it for a lane a template hides by sizing it to 0: drawn at no height, the
   * lane's ropes and swimmer degenerate, which Android 16's player fails on and Android 17's
   * renders very slowly. The canvas's clip still hides it.
   */
  heightPx: RemoteFloat? = null,
) {
  RemoteCanvas(modifier) {
    drawLane(
      colors = colors,
      direction = 1f.rf,
      position = progress,
      wake = colors.oddWake.copy(alpha = WakeAlpha).rc,
      turnClock = null,
      strokeClock = clock,
      h = heightPx ?: height,
    )
  }
}

/**
 * The swimmer doing endless laps of [lapSeconds] each (a divisor of 3600, see [SwimClock]), with a
 * flip turn at every wall: decoration for something that is ready and waiting, not a measure of
 * progress.
 */
@Composable
@RemoteComposable
fun SwimLaneLaps(
  modifier: RemoteModifier = RemoteModifier,
  colors: LaneColors = LaneColors.Pool,
  lapSeconds: Float = 8f,
  clock: RemoteFloat = LocalSwimClock.current,
) {
  RemoteCanvas(modifier) {
    val motion = LapMotion(clock, lapSeconds.rf)
    drawLane(
      colors = colors,
      direction = motion.direction,
      position = motion.position,
      wake =
        motion.parity
          .isLessThan(0.5f.rf)
          .select(
            colors.oddWake.copy(alpha = WakeAlpha).rc,
            colors.evenWake.copy(alpha = WakeAlpha).rc,
          ),
      turnClock = motion.lapClock,
      strokeClock = clock,
    )
  }
}

/**
 * Open water with no lane: [WaterBackground] with the swimmer at the surface, doing endless laps of
 * the canvas width with a flip turn at each edge when [swimming], or treading water by the left
 * edge when not, or standing still on the deck while [standing]. [swimmerSize] is the swimmer's
 * band as a fraction of the height. A [season] swaps the water and the swimmer's cap and adds its
 * own scene, moving on the same clock.
 *
 * With a [progress] of 0 or more (0 at the left edge, 1 at the right) the pool is a progress bar
 * instead: the swimmer strokes left to right and sits [progress] of the way across, whatever
 * [swimming] and [standing] say. Below 0 there is no progress.
 *
 * Everything that can change while the document plays is a remote value, so a host can move the
 * swimmer, set it swimming or stand it on the deck by writing named values into the player, with no
 * new capture. [season] and [amplitude] stay fixed: one picks which scene is drawn, the other is
 * built into the wave paths.
 */
@Composable
@RemoteComposable
fun SwimmingPool(
  modifier: RemoteModifier = RemoteModifier,
  water: WaterColors = WaterColors.Night,
  swimmer: SwimmerColors = SwimmerColors.Default,
  swimming: RemoteBoolean = true.rb,
  level: RemoteFloat = 0.6f.rf,
  crests: RemoteInt = 3.ri,
  bubbles: RemoteInt = 5.ri,
  bubbleScale: RemoteFloat = 0.5f.rf,
  swimmerSize: RemoteFloat = 0.24f.rf,
  lapSeconds: RemoteFloat = 9f.rf,
  clock: RemoteFloat = LocalSwimClock.current,
  amplitude: Float = 0.05f,
  standing: RemoteBoolean = false.rb,
  season: PoolSeason = PoolSeason.None,
  progress: RemoteFloat = NoProgress.rf,
) {
  val water = season.water ?: water
  val swimmer = season.swimmer ?: swimmer
  RemoteCanvas(modifier) {
    val w = width
    val h = height
    val tracking = progress.isGreaterThanOrEqualTo(0f.rf)
    // Progress puts the swimmer in the water, whatever else is set.
    val stood = standing.and(tracking.not())
    val lapping = swimming.and(tracking.not())
    val treading = swimming.not().and(tracking.not())
    // A still deck: no bubbles and a stopped clock for the water and the season's scene.
    val sceneClock = stood.select(0f.rf, clock)
    drawWater(
      water,
      level,
      crests,
      stood.select(0.ri, bubbles),
      sceneClock,
      bubbleScale = bubbleScale,
      amplitude = amplitude,
    )
    drawSeasonSky(season, level, sceneClock)
    val band = h * swimmerSize
    clipRect(0f.rf, 0f.rf, w, h) {
      // Both figures are drawn; the one not in use is scaled to nothing.
      val onDeck = stood.select(band, 0f.rf)
      translate(w * 0.12f, h * level) {
        scale(onDeck, onDeck, offset(0f, 0f)) { drawStandingSwimmer(swimmer) }
      }
      translate(0f.rf, h * level - band * 0.45f) {
        val lane = LaneGeometry(w, band, wall = 0f.rf)
        val inWater = stood.select(0f.rf, 1f.rf)
        val motion = LapMotion(clock, lapSeconds)
        val direction = lapping.select(motion.direction, 1f.rf)
        val clampedProgress = clamp(progress, 0f, 1f)
        // Progress updates arrive every 0.5s; a matching 0.5s linear tween keeps a steady download
        // swimming continuously instead of pausing between ticks.
        val animatedProgress =
          if (progress.constantValueOrNull != null) clampedProgress
          else animateLinear(clampedProgress, ProgressTweenSeconds)
        val position = tracking.select(animatedProgress, lapping.select(motion.position, 0f.rf))
        // Off the laps the turn has long finished, which leaves the steady swimming pose.
        val turnClock = lapping.select(motion.lapClock, SettledTurnSeconds.rf)
        // Treading water: bobbing by the wall, unhurried strokes.
        val bob = treading.select(sin(clock * (TwoPi / 3f)) * band * 0.05f, 0f.rf)
        drawPushOffBubbles(
          swimmer.splash,
          lane.startX(direction),
          lane.mid,
          band * inWater,
          direction,
          turnClock,
        )
        drawSwimmer(
          swimmer,
          lane.swimmerX(direction, position),
          lane.mid + bob,
          lane.unit * inWater,
          direction,
          turnClock,
          treading.select(clock * 0.3f, clock),
        )
      }
    }
    drawSeasonFront(season, level, sceneClock)
  }
}

/** [SwimmingPool]'s progress when there is none. */
const val NoProgress = -1f

/** Duration of the linear tween between swimmer progress updates, matching the 0.5s tick. */
private const val ProgressTweenSeconds = 0.5f

/** Long past a flip turn and its glide, where [drawSwimmer] settles on the steady pose. */
private const val SettledTurnSeconds = 100f

private fun RemoteDrawScope.drawStandingSwimmer(colors: SwimmerColors) {
  val limb = RemotePaint {
    color = colors.skin.rc
    style = StrokeStyle
    strokeWidth = 0.10f.rf
    strokeCap = RoundCap
  }
  drawLine(limb, offset(-0.15f, 0.08f), offset(-0.22f, 0.43f))
  drawLine(limb, offset(0.15f, 0.08f), offset(0.22f, 0.43f))
  drawRoundRect(
    fill(colors.suit),
    offset(-0.16f, -0.02f),
    RemoteSize(0.32f.rf, 0.48f.rf),
    cornerRadius(0.12f, 0.12f),
  )
  drawCircle(fill(colors.skin), 0.17f.rf, offset(0f, -0.20f))
  drawArc(
    fill(colors.cap),
    180f.rf,
    180f.rf,
    true,
    offset(-0.17f, -0.38f),
    RemoteSize(0.34f.rf, 0.34f.rf),
  )
  drawCapTrim(colors, hx = 0f, hy = -0.20f, trailing = 0f)
  drawCircle(fill(colors.goggles), 0.045f.rf, offset(-0.07f, -0.20f))
  drawCircle(fill(colors.goggles), 0.045f.rf, offset(0.07f, -0.20f))
}

/** Endless laps of [lapSeconds]: which way, how far, and seconds since the last wall. */
private class LapMotion(clock: RemoteFloat, lapSeconds: RemoteFloat) {
  private val laps = clock / lapSeconds
  private val lapIndex = floor(laps)
  /** 0 on odd laps (the first), 1 on even laps. */
  val parity = lapIndex % 2f
  /** +1, -1, +1, -1… */
  val direction = parity * -2f + 1f
  val lapClock = (laps - lapIndex) * lapSeconds
  private val swimStart = TurnSeconds + GlideSeconds
  private val swim = (lapClock - swimStart) / (lapSeconds - swimStart)
  /** The push off carries the first fifth of the lap; steady strokes carry the rest. */
  val position =
    selectIfLt(
      lapClock,
      swimStart.rf,
      easeOut(glideFraction(lapClock)) * 0.2f,
      clamp(swim, 0f, 1f) * 0.8f + 0.2f,
    )
}

/** Where things sit in a lane [w] wide and [h] high with walls [wall] thick. */
private class LaneGeometry(val w: RemoteFloat, val h: RemoteFloat, val wall: RemoteFloat) {
  val mid = h * 0.5f
  /** Swimmer scale: one unit is roughly head plus torso; with arms and legs ~1.4 units. */
  val unit = h * 0.8f
  /** From the swimmer's centre to its fingertips or toes. */
  val reach = unit * 0.7f
  val span = w - wall * 2f - reach * 2f

  fun swimmerX(direction: RemoteFloat, position: RemoteFloat) =
    w * 0.5f + direction * (position - 0.5f) * span

  /** The wall the lap swum in [direction] starts from. */
  fun startX(direction: RemoteFloat) = w * 0.5f - direction * (span * 0.5f + reach)
}

private const val WakeAlpha = 0.8f

/** How long the somersault at the wall takes, in seconds. */
private const val TurnSeconds = 0.7f
/** How long the streamlined glide off the wall takes, in seconds. */
private const val GlideSeconds = 0.9f

private fun glideFraction(turnClock: RemoteFloat) =
  clamp((turnClock - TurnSeconds) / GlideSeconds, 0f, 1f)

private fun easeOut(t: RemoteFloat) = t * (t * -1f + 2f)

/**
 * Lane, ropes, wake and swimmer. [position] runs 0 → 1 from the start wall of the lap swum in
 * [direction] (+1 rightwards). With a [turnClock] the swimmer starts the lap facing the wall it
 * just reached, somersaults, glides off on its back and rolls over before stroking again.
 */
private fun RemoteDrawScope.drawLane(
  colors: LaneColors,
  direction: RemoteFloat,
  position: RemoteFloat,
  wake: RemoteColor,
  turnClock: RemoteFloat?,
  strokeClock: RemoteFloat,
  h: RemoteFloat = height,
) {
  val w = width
  val wall = h * 0.12f
  val lane = LaneGeometry(w, h, wall)
  val mid = lane.mid
  val swimmerX = lane.swimmerX(direction, position)
  val startX = lane.startX(direction)

  clipRect(0f.rf, 0f.rf, w, h) {
    // Square: the host (or the caller's clip) gives the lane its outer shape.
    drawRect(fill(colors.water), offset(0f, 0f), RemoteSize(w, h))
    // Wake: from the start wall to the swimmer's toes.
    val wakeEnd = swimmerX - direction * lane.reach
    val wakeLeft = selectIfLt(startX, wakeEnd, startX, wakeEnd)
    val wakeWidth = (wakeEnd - startX) * direction
    drawRoundRect(
      RemotePaint {
        color = wake
        style = FillStyle
      },
      RemoteOffset(wakeLeft, mid - h * 0.15f),
      RemoteSize(clampZero(wakeWidth), h * 0.3f),
      cornerRadius(h * 0.15f, h * 0.15f),
    )
    // The black line on the pool floor, with its T a little short of each wall.
    val floor = fill(colors.floorLine.copy(alpha = 0.7f))
    val lineInset = wall + h * 0.35f
    drawRect(
      floor,
      RemoteOffset(lineInset, mid - h * 0.04f),
      RemoteSize(w - lineInset * 2f, h * 0.08f),
    )
    drawRect(floor, RemoteOffset(lineInset, mid - h * 0.18f), RemoteSize(h * 0.08f, h * 0.36f))
    drawRect(
      floor,
      RemoteOffset(w - lineInset - h * 0.08f, mid - h * 0.18f),
      RemoteSize(h * 0.08f, h * 0.36f),
    )
    drawRopes(colors, w, h)
    drawWalls(w, h, wall)
    if (turnClock != null) {
      drawPushOffBubbles(colors.swimmer.splash, startX, mid, h, direction, turnClock)
    }
    drawSwimmer(colors.swimmer, swimmerX, mid, lane.unit, direction, turnClock, strokeClock)
  }
}

/** Alternating lane-rope floats along the top and bottom edges. */
private fun RemoteDrawScope.drawRopes(colors: LaneColors, w: RemoteFloat, h: RemoteFloat) {
  val spacing = h * 0.3f
  val radius = h * 0.075f
  for (edge in listOf(0.09f, 0.91f)) {
    val y = h * edge
    // Two interleaved loops rather than a colour expression per float. Arguments are
    // (from, until, step).
    loop(spacing * 0.5f, w, spacing * 2f) { x ->
      drawCircle(fill(colors.ropeA), radius, RemoteOffset(x, y))
    }
    loop(spacing * 1.5f, w, spacing * 2f) { x ->
      drawCircle(fill(colors.ropeB), radius, RemoteOffset(x, y))
    }
  }
}

private fun RemoteDrawScope.drawWalls(w: RemoteFloat, h: RemoteFloat, wall: RemoteFloat) {
  val tile = fill(Color(0xFFE9F4F7))
  drawRect(tile, offset(0f, 0f), RemoteSize(wall, h))
  drawRect(tile, RemoteOffset(w - wall, 0f.rf), RemoteSize(wall, h))
}

/** A burst of bubbles off the wall as the swimmer pushes away from it. */
private fun RemoteDrawScope.drawPushOffBubbles(
  splash: Color,
  wallX: RemoteFloat,
  mid: RemoteFloat,
  h: RemoteFloat,
  direction: RemoteFloat,
  turnClock: RemoteFloat,
) {
  val life = clamp((turnClock - TurnSeconds * 0.6f) / 1.3f, 0f, 1f)
  // 0 before the burst, 1 for its life, 0 again once it has risen away.
  val alive = clamp((turnClock - TurnSeconds * 0.6f) * 20f, 0f, 1f) * (life * -1f + 1f)
  val stroke = RemotePaint {
    color = splash.copy(alpha = 0.85f).rc
    style = StrokeStyle
    strokeWidth = h * 0.035f
  }
  for (i in 0 until 4) {
    val drift = direction * h * (0.15f + i * 0.17f) * life
    val rise = h * (0.05f + i * 0.06f) * life
    drawCircle(
      stroke,
      h * (0.05f + (i % 2) * 0.025f) * alive,
      RemoteOffset(wallX + drift, mid + h * (i % 2 * 0.2f - 0.1f) - rise),
    )
  }
}

/**
 * The swimmer centred on ([x], [y]) facing [direction]. During a turn it starts facing the other
 * way, somersaults half a turn (head first, down into the water) and rolls back upright as it
 * glides; rotate(180°) then a vertical flip is the same as facing the new direction, so the pose
 * lands exactly on the steady swimming one.
 */
private fun RemoteDrawScope.drawSwimmer(
  colors: SwimmerColors,
  x: RemoteFloat,
  y: RemoteFloat,
  unit: RemoteFloat,
  direction: RemoteFloat,
  turnClock: RemoteFloat?,
  strokeClock: RemoteFloat,
) {
  val armBase = (strokeClock * 400f) % 360f
  val kickBase = sin(strokeClock * (TwoPi / 0.4f)) * 0.07f
  if (turnClock == null) {
    translate(x, y) {
      scale(unit * direction, unit, offset(0f, 0f)) { drawSwimmerFigure(colors, armBase, kickBase) }
    }
    return
  }
  val tumble = clamp(turnClock / TurnSeconds, 0f, 1f) * 180f
  val glide = glideFraction(turnClock)
  // 1 → -1, snapping through the middle rather than squashing flat.
  val rollLinear = clamp(glide / 0.7f, 0f, 1f) * -2f + 1f
  val roll = rollLinear * 0.6f + copySign(0.4f, rollLinear)
  // Streamlined (arms forward, legs together) until the glide is mostly done.
  val strokes = clamp((turnClock - TurnSeconds - GlideSeconds * 0.6f) / 0.3f, 0f, 1f)
  val tumbleSin = sin(toRad(tumble))
  // Duck under while somersaulting, tucked into a ball.
  val dip = tumbleSin * unit * 0.12f
  val tuck = tumbleSin * -0.35f + 1f
  translate(x, y + dip) {
    scale(unit * direction * -1f, unit, offset(0f, 0f)) {
      rotate(tumble, offset(0f, 0f)) {
        scale(tuck, roll, offset(0f, 0f)) {
          drawSwimmerFigure(colors, armBase * strokes, kickBase * strokes)
        }
      }
    }
  }
}

/**
 * Side view, facing +x, centred on the torso, in swimmer units. [armAngle] windmills the arms in
 * degrees (0 = reaching forward); [kick] is the flutter kick's vertical swing.
 */
private fun RemoteDrawScope.drawSwimmerFigure(
  colors: SwimmerColors,
  armAngle: RemoteFloat,
  kick: RemoteFloat,
) {
  val limb = { color: Color, width: Float ->
    RemotePaint {
      this.color = color.rc
      style = StrokeStyle
      strokeWidth = width.rf
      strokeCap = RoundCap
    }
  }
  val shoulder = offset(0.16f, -0.02f)
  val farSkin = colors.skin.copy(red = colors.skin.red * 0.85f, green = colors.skin.green * 0.8f)
  // Far arm and leg first, so the near ones overlap them.
  rotate(armAngle + 180f, shoulder) {
    drawLine(limb(farSkin, 0.11f), shoulder, offset(0.5f, -0.02f))
  }
  drawLine(limb(farSkin, 0.12f), offset(-0.28f, 0f), RemoteOffset(-0.6f.rf, kick * -1f))
  drawLine(limb(colors.skin, 0.12f), offset(-0.28f, 0f), RemoteOffset(-0.6f.rf, kick))
  drawRoundRect(
    fill(colors.suit),
    offset(-0.36f, -0.14f),
    RemoteSize(0.58f.rf, 0.28f.rf),
    cornerRadius(0.14f, 0.14f),
  )
  // Head, cap (top half) and goggles.
  drawCircle(fill(colors.skin), 0.16f.rf, offset(0.34f, -0.04f))
  drawArc(
    fill(colors.cap),
    180f.rf,
    180f.rf,
    true,
    offset(0.17f, -0.215f),
    RemoteSize(0.34f.rf, 0.34f.rf),
  )
  drawCapTrim(colors, hx = 0.34f, hy = -0.04f, trailing = -1f)
  drawCircle(fill(colors.goggles), 0.055f.rf, offset(0.45f, -0.05f))
  drawCircle(fill(Color.White.copy(alpha = 0.8f)), 0.018f.rf, offset(0.465f, -0.068f))
  rotate(armAngle, shoulder) { drawLine(limb(colors.skin, 0.11f), shoulder, offset(0.5f, -0.02f)) }
  // Flutter-kick splashes off the feet.
  val splash = clampZero(kick) * 0.6f + 0.02f
  drawCircle(fill(colors.splash.copy(alpha = 0.8f)), splash, RemoteOffset(-0.66f.rf, kick * -1f))
  drawCircle(fill(colors.splash.copy(alpha = 0.6f)), splash * 0.7f, offset(-0.74f, -0.1f))
}

/**
 * The cap's trim, for a head of radius ~0.16 centred on ([hx], [hy]): a band along its edge and a
 * bobble at the crown, pushed [trailing] (-1 behind a swimmer facing +x, 0 straight up for one
 * standing).
 */
private fun RemoteDrawScope.drawCapTrim(
  colors: SwimmerColors,
  hx: Float,
  hy: Float,
  trailing: Float,
) {
  colors.brim?.let {
    drawRoundRect(
      fill(it),
      offset(hx - 0.18f, hy - 0.05f),
      RemoteSize(0.36f.rf, 0.07f.rf),
      cornerRadius(0.035f, 0.035f),
    )
  }
  colors.pompom?.let { drawCircle(fill(it), 0.07f.rf, offset(hx + 0.16f * trailing, hy - 0.19f)) }
}
