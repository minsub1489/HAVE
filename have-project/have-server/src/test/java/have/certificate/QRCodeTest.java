package have.certificate;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.util.Base64;

import javax.imageio.ImageIO;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;

class QRCodeTest {

    @Test
    void QR은_공유_링크의_토큰_조각까지_보존한다() throws Exception {
        String url = "http://localhost:8080/verify/index.html#" + "a9".repeat(16);
        String data = QRCode.getPngDataUrl(url);
        String prefix = "data:image/png;base64,";
        assertThat(data).startsWith(prefix);
        var image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(data.substring(prefix.length()))));
        int width = image.getWidth(), height = image.getHeight();
        var source = new RGBLuminanceSource(width, height, image.getRGB(0, 0, width, height, null, 0, width));
        assertThat(new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText()).isEqualTo(url);
    }
}
