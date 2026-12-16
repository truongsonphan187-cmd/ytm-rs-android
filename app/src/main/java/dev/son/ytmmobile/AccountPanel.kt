package dev.son.ytmmobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

@Composable
fun WebAccountPanel(close: () -> Unit, open: (Boolean) -> Unit, clear: () -> Unit) {
    val browser = LocalUriHandler.current
    var confirming by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    if (confirming) {
        AlertDialog(
            onDismissRequest={ if (!clearing) confirming=false },
            title={ Text("Xóa phiên web trong ytm-rs?") },
            text={ Text("Ứng dụng sẽ dừng phát, bỏ hàng đợi và xóa dữ liệu trang web trong ytm-rs. Tài khoản Google trên điện thoại vẫn giữ nguyên.") },
            confirmButton={ TextButton(enabled=!clearing,onClick={
                clearing=true
                android.webkit.CookieManager.getInstance().removeAllCookies {
                    android.webkit.WebStorage.getInstance().deleteAllData()
                    clear()
                }
            }) { Text("Xóa phiên web") } },
            dismissButton={ TextButton(enabled=!clearing,onClick={confirming=false}) { Text("Hủy") } }
        )
        return
    }
    AlertDialog(
        onDismissRequest=close,
        title={Text("YouTube Music trên web")},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Dùng cùng tài khoản Google và kênh YouTube. Kiểm tra ảnh đại diện trên Trang chủ để biết kênh đang dùng.")
                Button(onClick={open(true)},modifier=Modifier.fillMaxWidth()) { Text("Đăng nhập trên web") }
                OutlinedButton(onClick={open(false)},modifier=Modifier.fillMaxWidth()) { Text("Mở Trang chủ") }
                Text("Bấm “Mở danh sách trong ytm-rs” để nghe theo thứ tự trên web. Phiên đăng nhập nằm trong trình duyệt của ứng dụng. Trình phát riêng chưa ghi lịch sử lên Google.")
                Text("Nếu Google từ chối đăng nhập, mở YouTube Music bên ngoài rồi chia sẻ bài hát sang ytm-rs.")
                TextButton(onClick={runCatching { browser.openUri(MusicPage.HOME) }}) { Text("Mở bên ngoài") }
                TextButton(onClick={confirming=true}) { Text("Xóa phiên web…") }
            }
        },
        confirmButton={ TextButton(onClick=close) { Text("Đóng") } }
    )
}

@Composable fun AccountPanel(google: GoogleAccess, close: () -> Unit, show: (Boolean) -> Unit, disconnect: () -> Unit) {
    val profile = google.profile
    val browser = LocalUriHandler.current
    AlertDialog(
        onDismissRequest=close,
        title={ Text(profile?.name ?: "Kết nối với Google") },
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if (profile == null) {
                    Text("Chọn tài khoản Google bạn dùng cho YouTube Music. Ứng dụng chỉ xin quyền đọc YouTube để tìm kênh và video nhạc bạn đã thích.")
                    Text("App dùng mã bài đã thích để tìm gợi ý trên YouTube và trộn vào Radio. Lượt nghe chưa đồng bộ lên Google.")
                } else {
                    Text("Kênh YouTube · ${profile.name}")
                    Text("Tìm thấy ${profile.likes.size} bài trong tối đa 250 video đã thích gần đây.")
                    if (profile.likes.isNotEmpty()) {
                        Button(onClick={show(false)}) { Text("Gợi ý từ nhạc đã thích") }
                        OutlinedButton(onClick={show(true)}) { Text("Mở nhạc đã thích") }
                    }
                    Text("Ngắt kết nối trên máy sẽ dừng phát và xóa hàng đợi. Để thu hồi quyền, mở trang quản lý của Google.")
                    TextButton(onClick=disconnect) { Text("Ngắt kết nối trên máy") }
                }
                if (google.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (google.message.isNotBlank()) Text(google.message,color=MaterialTheme.colorScheme.error)
                TextButton(onClick={ runCatching { browser.openUri("https://myaccount.google.com/connections") } }) { Text("Quản lý quyền Google") }
            }
        },
        confirmButton={ TextButton(onClick={google.start()},enabled=!google.busy) { Text(if(profile == null) "Tiếp tục với Google" else "Cập nhật") } },
        dismissButton={ TextButton(onClick=close) { Text("Đóng") } }
    )
}
