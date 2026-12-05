package com.hencalo.tracking

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hencalo.ui.theme.HenCaloTheme
import com.hencalo.ui.theme.NeuButton
import com.hencalo.ui.theme.NeuCard
import com.hencalo.ui.theme.NeuColors

class HealthConnectRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HenCaloTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(NeuColors.Background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = "Quyền dữ liệu Health Connect",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    NeuCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "HenCalo chỉ đọc và ghi các chỉ số sức khỏe (bước chân, cân nặng, bữa ăn, nước uống và bài tập) để đồng bộ 2 chiều với Health Connect và Samsung Health.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Dữ liệu được lưu trữ ưu tiên trên thiết bị của bạn và chỉ đồng bộ lên tài khoản Firebase cá nhân khi bạn sử dụng tính năng sao lưu Cloud.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    NeuButton(
                        text = "Đã hiểu",
                        accent = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { finish() },
                    )
                }
            }
        }
    }
}
