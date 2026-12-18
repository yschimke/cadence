@file:Suppress("RestrictedApi", "RestrictedApiAndroidX")

package ee.schimke.cadence.swim.androidx

import androidx.compose.remote.core.operations.utilities.easing.GeneralEasing
import androidx.compose.remote.creation.compose.layout.RemoteCornerRadius
import androidx.compose.remote.creation.compose.layout.RemoteOffset
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemotePaintingStyle
import androidx.compose.remote.creation.compose.state.RemoteStrokeCap
import androidx.compose.remote.creation.compose.state.animateRemoteFloat
import androidx.compose.remote.creation.compose.state.rf

// The AndroidX alpha's spelling of what ../SwimCompat.kt names for rc-players' creation API. The
// rest of this package is generated from the drawing next to that file (generateAndroidxBinding).

internal val FillStyle = RemotePaintingStyle.Fill
internal val StrokeStyle = RemotePaintingStyle.Stroke
internal val RoundCap = RemoteStrokeCap.Round

internal fun offset(x: Float, y: Float) = RemoteOffset(x.rf, y.rf)

internal fun cornerRadius(x: Float, y: Float = x) = RemoteCornerRadius(x.rf, y.rf)

internal fun cornerRadius(x: RemoteFloat, y: RemoteFloat = x) = RemoteCornerRadius(x, y)

internal fun animateLinear(value: RemoteFloat, durationSeconds: Float): RemoteFloat =
  animateRemoteFloat(value, duration = durationSeconds, type = GeneralEasing.CUBIC_LINEAR)
