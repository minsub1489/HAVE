package have.certificate;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;

import javax.imageio.ImageIO;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** UC07 — 생성 직후 응답에만 공유 링크의 QR 이미지를 담는다. */
final class QRCode {

    private static final Logger LOG = LoggerFactory.getLogger(QRCode.class);
    private static final int SIZE = 240;

    private QRCode() {
    }

    static String getPngDataUrl(String link) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, SIZE, SIZE,
                    Map.of(EncodeHintType.CHARACTER_SET, "UTF-8"));
            BufferedImage image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    image.setRGB(x, y, matrix.get(x, y) ? 0xff000000 : 0xffffffff);
                }
            }
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            if (ImageIO.write(image, "png", data)) {
                return "data:image/png;base64," + Base64.getEncoder().encodeToString(data.toByteArray());
            }
        } catch (IOException | WriterException error) {
            LOG.warn("공유 링크 QR을 생성하지 못했습니다: {}", error.getClass().getSimpleName());
        }
        return null;
    }
}
