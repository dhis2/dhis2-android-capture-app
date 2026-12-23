package org.dhis2.tracker.input.ui.provider

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.dhis2.tracker.input.ui.state.TrackerInputUiState
import org.dhis2.tracker.input.ui.state.inputState
import org.dhis2.tracker.input.ui.state.supportingText
import org.hisp.dhis.mobile.ui.designsystem.component.InputRadioButton
import org.hisp.dhis.mobile.ui.designsystem.component.InputStyle
import org.hisp.dhis.mobile.ui.designsystem.component.RadioButtonData

@Composable
fun TrackerRadioButtonInputProvider(
    model: TrackerInputUiState,
    inputStyle: InputStyle,
    modifier: Modifier,
    onValueChange: (String?) -> Unit,
) {
    val dataMap =
        buildMap {
            model.optionSetConfiguration?.options.let { optionDataList ->
                optionDataList?.forEach { optionData ->
                    put(
                        optionData.code,
                        RadioButtonData(
                            uid = optionData.code,
                            selected = model.value == optionData.code,
                            enabled = true,
                            textInput = optionData.displayName,
                        ),
                    )
                }
            }
        }

    val (codeList, data) = dataMap.toList().unzip()

    InputRadioButton(
        modifier = modifier,
        inputStyle = inputStyle,
        title = model.label,
        radioButtonData = data,
        orientation = model.orientation,
        state = model.inputState(),
        supportingText = model.supportingText(),
        legendData = model.legend,
        isRequired = model.mandatory,
        itemSelected = data.find { it.selected },
        onItemSelected = { item ->
            if (item != null) {
                val selectedIndex = data.indexOf(item)
                onValueChange(codeList[selectedIndex])
            } else {
                onValueChange(null)
            }
        },
    )
}
