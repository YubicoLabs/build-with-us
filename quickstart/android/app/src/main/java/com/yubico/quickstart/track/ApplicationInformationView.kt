package com.yubico.quickstart.track

import android.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Preview
@Composable
private fun ApplicationApplicationInformationViewPreview() {
    ApplicationInformationView(
        information = mapOf(
            "device" to mapOf(
                "info" to "value"
            )
        ),
        onFinished = {},
        copy = {},
    )
}

@Composable
fun ApplicationInformationView(
    information: Map<String, Map<String, Any?>>,
    onFinished: () -> Unit,
    copy: (String) -> Unit,
) {
    Card(
        modifier = Modifier.padding(32.dp),
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
        ) {
            var expandedCategories: Map<String, Boolean> by remember {
                mutableStateOf(emptyMap())
            }

            Text(
                modifier = Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.headlineLarge,
                text = "Information"
            )

            LazyColumn {
                for (category in information.keys) {
                    item {
                        InformationHeader(
                            title = category,
                            expanded = expandedCategories.getOrDefault(
                                key = category,
                                defaultValue = true
                            )
                        ) {
                            expandedCategories = expandedCategories.copy(
                                category,
                                !expandedCategories.getOrDefault(
                                    category, true
                                )
                            )
                        }
                    }

                    val showCategory = expandedCategories.getOrDefault(category, true)
                    if (showCategory) {
                        val categoryMap = information.getOrDefault(category, emptyMap())
                        for (key in categoryMap.keys) {
                            item {
                                InformationRow(
                                    key,
                                    categoryMap[key],
                                    copy
                                )
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        Button(onClick = onFinished) { Text(stringResource(R.string.ok)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InformationHeader(
    title: String,
    expanded: Boolean,
    clicked: () -> Unit
) {
    Row(
        modifier = Modifier
            .clickable {
                clicked()
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            style = MaterialTheme.typography.headlineMedium,
            fontFamily = FontFamily.Monospace,
            text = title
        )
        Spacer(modifier = Modifier.weight(1f))

        val resource = if (expanded) {
            R.drawable.arrow_down_float
        } else {
            R.drawable.arrow_up_float
        }

        Icon(
            modifier = Modifier.padding(8.dp),
            painter = painterResource(resource),
            contentDescription = null,
        )
    }
}

@Composable
private fun InformationRow(
    title: String,
    value: Any?,
    onCopyToClipBoard: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .clickable {
                onCopyToClipBoard(
                    "$title\n${
                        when (value) {
                            is ByteArray -> value.toHexString()
                            else -> value
                        }
                    }"
                )
            },
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            text = title,
        )

        when (value) {
            is List<*> ->
                Column(
                    horizontalAlignment = Alignment.End,
                ) {
                    value.forEachIndexed { index, element ->
                        Row(
                            modifier = Modifier
                                .height(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BoxedLine(
                                when {
                                    value.size == 1 -> Cap.None
                                    index == 0 -> Cap.Start
                                    index < value.size - 1 -> Cap.Mid
                                    else -> Cap.End
                                }
                            )

                            when (element) {
                                is HashMap<*, *> -> {
                                    val line =
                                        element.map { (k, v) ->
                                            "$k: '$v'"
                                        }.joinToString(", ")

                                    Text(
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.End,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        text = line
                                    )
                                }

                                else ->
                                    Text(
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.End,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        text = "$element"
                                    )
                            }
                        }
                    }
                }

            is Map<*, *> ->
                Column(
                    horizontalAlignment = Alignment.End,
                ) {
                    value.keys.forEachIndexed { index, key ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BoxedLine(
                                when {
                                    value.size == 1 -> Cap.None
                                    index == 0 -> Cap.Start
                                    index < value.size - 1 -> Cap.Mid
                                    else -> Cap.End
                                }
                            )

                            Text(
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.End,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                text = "$key: '${value[key]}'"
                            )
                        }
                    }
                }

            is ByteArray -> {
                Column(
                    horizontalAlignment = Alignment.End,
                ) {
                    val chunked = value.toHexString().chunked(16)
                    chunked.forEachIndexed { index, chunk ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BoxedLine(
                                when {
                                    chunked.size == 1 -> Cap.None
                                    index == 0 -> Cap.Start
                                    index < chunked.size - 1 -> Cap.Mid
                                    else -> Cap.End
                                }
                            )
                            Text(
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.End,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                text = chunk
                            )
                        }
                    }
                }
            }

            else -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BoxedLine(Cap.None)

                    Text(
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.End,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        text = "$value"
                    )
                }
            }
        }
    }
}

sealed class Cap {
    object Start : Cap()
    object Mid : Cap()
    object End : Cap()

    object None : Cap()
}

@Composable
fun RowScope.BoxedLine(
    cap: Cap,
    leadColor: Color = MaterialTheme.colorScheme.onBackground,
    followerColor: Color = MaterialTheme.colorScheme.onBackground,
    verticalColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    val startColor = when (cap) {
        is Cap.None -> leadColor

        is Cap.Start -> leadColor
        is Cap.Mid -> Color.Transparent
        is Cap.End -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .width(8.dp)
            .height(0.5.dp)
            .background(startColor)
    )

    val topColor = when (cap) {
        is Cap.None -> Color.Transparent

        is Cap.Start -> Color.Transparent
        is Cap.Mid -> verticalColor
        is Cap.End -> verticalColor
    }

    val bottomColor = when (cap) {
        is Cap.None -> Color.Transparent
        is Cap.Start -> verticalColor
        is Cap.Mid -> verticalColor
        is Cap.End -> Color.Transparent
    }
    Column {
        Box(
            modifier = Modifier
                .width(0.5.dp)
                .height(8.dp)
                .background(topColor)
        )
        Box(
            modifier = Modifier
                .width(0.5.dp)
                .height(8.dp)
                .background(bottomColor)
        )
    }
    Box(
        modifier = Modifier
            .padding(end = 4.dp)
            .weight(1f)
            .height(0.5.dp)
            .background(followerColor)
    )
}

private fun <T1, T2> Map<T1, T2>.copy(
    key: T1,
    value: T2
): Map<T1, T2> {
    val updated = this.toMutableMap()
    updated[key] = value
    return updated
}
