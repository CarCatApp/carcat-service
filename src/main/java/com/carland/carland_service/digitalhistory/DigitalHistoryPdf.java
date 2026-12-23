package com.carland.carland_service.digitalhistory;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.spi.IIORegistry;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * tr: Rəqəmsal tarixçəni şablon səhifəsinə basır. Nömrə keçiddəndir, mətn maşının son halıdır.
 *     {@code includeAmounts} false olanda məbləğ, endirim və xərc sətri basılmır.
 *     QR və klik {@code digital-history.public-base-url}/verify/{nömrə} açır.
 * en: Prints the digital history onto the template pages. The number comes from the link; the text is the car's latest state.
 *     When {@code includeAmounts} is false, amounts, discounts and spend lines are not printed.
 *     The QR and the click open {@code digital-history.public-base-url}/verify/{number}.
 */
@Component
public class DigitalHistoryPdf {

    static {
        IIORegistry.getDefaultInstance().registerServiceProvider(
                new com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi());
    }

    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM.yy");

    private static final float PAGE_W = PDRectangle.A4.getWidth();
    private static final float PAGE_H = PDRectangle.A4.getHeight();
    private static final float LEFT = 48.2f;
    private static final float CONTENT_W = 498.9f;
    private static final float RIGHT = LEFT + CONTENT_W;
    private static final float FLOW_TOP = 64f;
    private static final float FLOW_LIMIT = 788f;

    private static final float INK_R = 11f / 255f;
    private static final float INK_G = 12f / 255f;
    private static final float INK_B = 14f / 255f;
    private static final float MUTED_R = 95f / 255f;
    private static final float MUTED_G = 101f / 255f;
    private static final float MUTED_B = 112f / 255f;
    private static final float HEADER_R = 0.067f;
    private static final float HEADER_G = 0.078f;
    private static final float HEADER_B = 0.098f;
    private static final float LINE_R = 0.898f;
    private static final float LINE_G = 0.906f;
    private static final float LINE_B = 0.918f;
    private static final float STRIP_R = 0.965f;
    private static final float STRIP_G = 0.965f;
    private static final float STRIP_B = 0.961f;
    private static final float ORANGE_R = 193f / 255f;
    private static final float ORANGE_G = 65f / 255f;
    private static final float ORANGE_B = 12f / 255f;
    static final String DEFAULT_PUBLIC_BASE = "https://digital-innovation.agency/carland/server-carland";

    private final String publicBaseUrl;

    public DigitalHistoryPdf() {
        this(DEFAULT_PUBLIC_BASE);
    }

    @Autowired
    public DigitalHistoryPdf(
            @Value("${digital-history.public-base-url:" + DEFAULT_PUBLIC_BASE + "}") String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public byte[] render(DigitalHistoryReport report) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDFont regular = loadFont(document, "NotoSans-Regular.ttf");
            PDFont bold = loadFont(document, "NotoSans-Bold.ttf");
            document.getDocumentInformation().setTitle(
                    DigitalHistoryCopy.of(report.lang()).documentTitle());
            document.getDocumentInformation().setAuthor("CarCat");
            Canvas canvas = new Canvas(document, regular, bold, report);
            canvas.draw();
            document.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("digital history pdf failed", ex);
        }
    }

    private static PDFont loadFont(PDDocument document, String file) throws IOException {
        try (InputStream in = DigitalHistoryPdf.class.getResourceAsStream("/fonts/" + file)) {
            if (in == null) {
                throw new IllegalStateException("font missing: " + file);
            }
            return PDType0Font.load(document, in, true);
        }
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = DigitalHistoryPdf.class.getResourceAsStream("/digitalhistory/" + name)) {
            if (in == null) {
                throw new IllegalStateException("pdf asset missing: " + name);
            }
            return in.readAllBytes();
        }
    }

    private final class Canvas {
        private final PDDocument document;
        private final PDFont regular;
        private final PDFont bold;
        private final DigitalHistoryReport report;
        private final DigitalHistoryCopy copy;
        private final String verifyUrl;
        private final PDImageXObject logo;
        private final PDImageXObject logoInk;
        private final PDImageXObject mascot;
        private final PDImageXObject plate;
        private final PDImageXObject qr;
        private final PDImageXObject photo;
        private final List<PDPage> pages = new ArrayList<>();
        private final String stampedAt;
        private PDPageContentStream stream;
        private float top;
        private float lastDotPdfY = -1f;

        private Canvas(PDDocument document, PDFont regular, PDFont bold, DigitalHistoryReport report)
                throws IOException {
            this.document = document;
            this.regular = regular;
            this.bold = bold;
            this.report = report;
            this.copy = DigitalHistoryCopy.of(report.lang());
            String code = blank(report.reportNo()) ? "" : report.reportNo().trim();
            this.verifyUrl = DigitalHistoryPaths.verifyUrl(publicBaseUrl, code);
            this.logo = image("carcat-logo.png");
            this.logoInk = image("carcat-logo-ink.png");
            this.mascot = image("carcat-mascot.png");
            this.plate = image("plate-badge.png");
            this.qr = PDImageXObject.createFromByteArray(document, DigitalHistoryQr.png(verifyUrl), "qr");
            this.photo = photo(report.photo());
            this.stampedAt = blank(report.issuedAt()) ? STAMP.format(ZonedDateTime.now(BAKU)) : report.issuedAt();
        }

        private void draw() throws IOException {
            cover();
            history();
            totalBar();
            centers();
            verify();
            closeStream();
            footers();
        }

        private void cover() throws IOException {
            open(false);
            fill(0, PAGE_H - 82.2f, PAGE_W, 82.2f, HEADER_R, HEADER_G, HEADER_B);
            fit(logo, LEFT, 28.3f, 92f, 25.5f, false);
            String title = copy.title();
            float titleSize = fitSize(title, bold, 9.5f, CONTENT_W - 120f);
            text(title, bold, titleSize, RIGHT - width(title, bold, titleSize), 27.4f, 1f, 1f, 1f);
            String stamp = "№ " + (blank(report.reportNo()) ? "" : report.reportNo()) + "    " + copy.issued() + " " + stampedAt;
            float stampSize = fitSize(stamp, regular, 9f, CONTENT_W - 120f);
            text(stamp, regular, stampSize, RIGHT - width(stamp, regular, stampSize), 45.2f, 1f, 1f, 1f);

            float titleMax = photo == null ? CONTENT_W : 230f;
            String brand = blank(report.brand()) ? report.model() : report.brand();
            String model = blank(report.brand()) ? "" : report.model();
            float brandSize = fitSize(brand, bold, 30f, titleMax);
            text(brand, bold, brandSize, LEFT, 122.8f, INK_R, INK_G, INK_B);
            if (!blank(model)) {
                float modelSize = fitSize(model, bold, 30f, titleMax);
                text(model, bold, modelSize, LEFT, 154.3f, INK_R, INK_G, INK_B);
            }
            PhotoBox carPhoto = photo == null ? PhotoBox.empty() : photoBox(photo.getWidth(), photo.getHeight());
            if (photo != null && carPhoto.w() > 0f) {
                stream.drawImage(photo, carPhoto.x(), PAGE_H - carPhoto.y() - carPhoto.h(), carPhoto.w(), carPhoto.h());
            }
            drawPlate();

            float shift = carPhoto.drop();
            float card = 263.2f + shift;
            round(LEFT, card, CONTENT_W, 77.7f, 12f, 1f, 1f, 1f, true);
            float col = CONTENT_W / 3f;
            vline(LEFT + col, card + 13.8f, card + 63.8f);
            vline(LEFT + col * 2f, card + 13.8f, card + 63.8f);
            float statMax = col - 24f;
            stat(LEFT, card, copy.mileage(), report.mileage(), copy.mileageOn(report.mileageUpdatedOn()), statMax);
            stat(LEFT + col, card, copy.serviceRecords(), Integer.toString(report.serviceCount()), report.period(), statMax);
            stat(LEFT + col * 2f, card, copy.centers(), Integer.toString(report.centerCount()), report.centerCities(), statMax);

            text(copy.technical(), bold, 11f, LEFT, 362.9f + shift, INK_R, INK_G, INK_B);
            specs(shift);
            fit(mascot, 371.5f, 398.7f + shift, 181.4f, 221.9f, false);

            chart(640.4f + shift);
        }

        private void drawPlate() throws IOException {
            float x = LEFT;
            float y = 199.2f;
            float w = 133.2f;
            float h = 29.8f;
            stream.drawImage(plate, x, PAGE_H - y - h, w, h);
            String value = blank(report.plate()) ? "" : report.plate();
            if (value.isEmpty()) {
                return;
            }
            float areaLeft = x + w * 0.185f;
            float areaRight = x + w * 0.96f;
            float area = areaRight - areaLeft;
            float size = fitSize(value, bold, 14f, area);
            float textX = areaLeft + (area - width(value, bold, size)) / 2f;
            float baseline = PAGE_H - y - (h + size * 0.35f) / 2f;
            raw(value, bold, size, textX, baseline, INK_R, INK_G, INK_B);
        }

        private void stat(float x, float card, String label, String value, String sub, float maxW) throws IOException {
            text(label, regular, 8.5f, x + 14.8f, card + 15f, MUTED_R, MUTED_G, MUTED_B);
            String shown = blank(value) ? "—" : value;
            String[] parts = splitKmMile(shown);
            if (!parts[1].isEmpty() && width(shown, bold, 18f) > maxW) {
                float kmSize = fitSize(parts[0], bold, 14f, maxW);
                float mileSize = fitSize(parts[1], bold, 12f, maxW);
                text(parts[0], bold, kmSize, x + 14.8f, card + 28f, INK_R, INK_G, INK_B);
                text(parts[1], bold, mileSize, x + 14.8f, card + 43f, INK_R, INK_G, INK_B);
                if (!blank(sub)) {
                    text(sub, regular, 8.5f, x + 14.8f, card + 58f, MUTED_R, MUTED_G, MUTED_B);
                }
                return;
            }
            float size = fitSize(shown, bold, 18f, maxW);
            text(shown, bold, size, x + 14.8f, card + 30.1f, INK_R, INK_G, INK_B);
            if (!blank(sub)) {
                text(sub, regular, 8.5f, x + 14.8f, card + 54.1f, MUTED_R, MUTED_G, MUTED_B);
            }
        }

        private void specs(float shift) throws IOException {
            List<DigitalHistoryReport.SpecLine> rows = report.specs() == null ? List.of() : report.specs();
            String note = report.technicalNote();
            float noteH = blank(note) ? 0f : 26f;
            float specTop = 391.9f + shift;
            float limit = 640.4f + shift - 16f - noteH;
            float step = rows.isEmpty() ? 23.55f : Math.min(23.55f, (limit - specTop) / rows.size());
            for (int i = 0; i < rows.size(); i++) {
                specAt(specTop + i * step, rows.get(i).label(), rows.get(i).value());
            }
            if (blank(note)) {
                return;
            }
            float y = specTop + rows.size() * step + 2f;
            for (String row : wrap(note, regular, 8f, 330f)) {
                text(row, regular, 8f, LEFT, y, MUTED_R, MUTED_G, MUTED_B);
                y += 11f;
            }
        }

        private void specAt(float y, String label, String value) throws IOException {
            text(label, regular, 9.5f, LEFT, y, MUTED_R, MUTED_G, MUTED_B);
            hairline(LEFT, y + 14f, 352f);
            if (blank(value)) {
                return;
            }
            float size = fitSize(value, regular, 9.5f, 150f);
            text(value, regular, size, 348f - width(value, regular, size), y, INK_R, INK_G, INK_B);
        }

        private void chart(float y) throws IOException {
            float h = 143.9f;
            round(LEFT, y, CONTENT_W, h, 12f, 1f, 1f, 1f, true);
            text(copy.chart(), bold, 11f, LEFT + 14.8f, y + 15.6f, INK_R, INK_G, INK_B);
            List<Spot> spots = spots();
            String average = average(spots);
            if (!average.isEmpty()) {
                float size = 8.5f;
                text(average, regular, size, RIGHT - 16f - width(average, regular, size), y + 17.6f,
                        MUTED_R, MUTED_G, MUTED_B);
            }
            if (spots.size() >= 2) {
                plot(spots, y);
            }
        }

        private void plot(List<Spot> spots, float cardTop) throws IOException {
            int min = spots.stream().mapToInt(Spot::km).min().orElse(0);
            int max = spots.stream().mapToInt(Spot::km).max().orElse(min);
            float plotLeft = LEFT + 36f;
            float plotRight = RIGHT - 28f;
            float plotTop = cardTop + 46f;
            float plotBottom = cardTop + 100f;
            int last = spots.size() - 1;
            float[] xs = new float[spots.size()];
            float[] ys = new float[spots.size()];
            for (int i = 0; i < spots.size(); i++) {
                xs[i] = spots.size() == 1 ? (plotLeft + plotRight) / 2f
                        : plotLeft + (plotRight - plotLeft) * i / last;
                float t = max == min ? 0.5f : (spots.get(i).km() - min) / (float) (max - min);
                ys[i] = PAGE_H - (plotBottom - t * (plotBottom - plotTop));
            }
            stream.setStrokingColor(INK_R, INK_G, INK_B);
            stream.setLineWidth(1.05f);
            stream.moveTo(xs[0], ys[0]);
            for (int i = 1; i < spots.size(); i++) {
                stream.lineTo(xs[i], ys[i]);
            }
            stream.stroke();
            float slot = spots.size() < 2 ? 80f : (plotRight - plotLeft) / last;
            int step = slot >= 46f ? 1 : (int) Math.ceil(46f / slot);
            for (int i = 0; i < spots.size(); i++) {
                disk(xs[i], ys[i], 3.4f, INK_R, INK_G, INK_B, true);
                if (i % step != 0 && i != last) {
                    continue;
                }
                String km = number(spots.get(i).km());
                String month = MONTH.format(spots.get(i).date());
                float kmW = width(km, bold, 7.5f);
                float monthW = width(month, regular, 7.5f);
                raw(km, bold, 7.5f, xs[i] - kmW / 2f, ys[i] + 7f, INK_R, INK_G, INK_B);
                text(month, regular, 7.5f, xs[i] - monthW / 2f, plotBottom + 6f, MUTED_R, MUTED_G, MUTED_B);
            }
        }

        private void history() throws IOException {
            open(true);
            text(copy.history(), bold, 18f, LEFT, top, INK_R, INK_G, INK_B);
            top += 28f;
            String note = copy.historyNote();
            for (String row : wrap(note, regular, 9.5f, CONTENT_W)) {
                text(row, regular, 9.5f, LEFT, top, MUTED_R, MUTED_G, MUTED_B);
                top += 13f;
            }
            top += 8f;
            if (report.visits().isEmpty()) {
                text(copy.empty(), regular, 10f, LEFT, top, INK_R, INK_G, INK_B);
                top += 18f;
                return;
            }
            for (DigitalHistoryReport.VisitBlock visit : report.visits()) {
                visitCard(visit);
                top += 10f;
            }
        }

        private void visitCard(DigitalHistoryReport.VisitBlock visit) throws IOException {
            List<Row> rows = rows(visit);
            String head = head(visit);
            List<String> headLines = wrap(head, bold, 11f, 350f);
            float headerH = 14f + headLines.size() * 15f + 6f;
            boolean amounts = report.includeAmounts();
            float foot = amounts ? 30f : 12f;
            int index = 0;
            boolean first = true;
            while (first || index < rows.size()) {
                float chunkHeaderH = first && !blank(visit.mileage())
                        ? Math.max(headerH, 48f)
                        : headerH;
                float room = FLOW_LIMIT - top;
                float need = chunkHeaderH + foot + (rows.isEmpty() ? 0 : 22f);
                if (room < need && top > FLOW_TOP + 8f) {
                    open(true);
                    room = FLOW_LIMIT - top;
                }
                int take = 0;
                float used = chunkHeaderH;
                while (index + take < rows.size()) {
                    float rowH = rowHeight(rows.get(index + take));
                    if (used + rowH + foot > room && take > 0) {
                        break;
                    }
                    used += rowH;
                    take++;
                    if (used + foot >= room) {
                        break;
                    }
                }
                float height = chunkHeaderH + foot;
                for (int i = 0; i < take; i++) {
                    height += rowHeight(rows.get(index + i));
                }
                float cardTop = top;
                cardShell(LEFT + 104.8f, cardTop, 394f, height, amounts);
                float pdfHead = PAGE_H - cardTop - 22f;
                if (first) {
                    dot(143f, pdfHead, repair(visit));
                }
                float textX = LEFT + 104.8f + 26f;
                float lineTop = cardTop + 12f;
                pin(LEFT + 104.8f + 12f, PAGE_H - lineTop - 12f);
                for (String line : headLines) {
                    text(line, bold, 11f, textX, lineTop, INK_R, INK_G, INK_B);
                    lineTop += 15f;
                }
                lineTop = cardTop + chunkHeaderH;
                for (int i = 0; i < take; i++) {
                    Row row = rows.get(index + i);
                    float rowH = rowHeight(row);
                    icon(row.wrench(), LEFT + 104.8f + 12f, PAGE_H - lineTop - 11f);
                    float cursor = lineTop;
                    for (String line : wrap(row.name(), regular, 9.5f, row.detail().isEmpty() ? 340f : 210f)) {
                        text(line, regular, 9.5f, textX, cursor, INK_R, INK_G, INK_B);
                        cursor += 12.5f;
                    }
                    if (!row.detail().isEmpty()) {
                        String detail = row.detail();
                        float detailSize = fitSize(detail, regular, 8.5f, 150f);
                        float dx = LEFT + 104.8f + 394f - 12f - width(detail, regular, detailSize);
                        text(detail, regular, detailSize, dx, lineTop, MUTED_R, MUTED_G, MUTED_B);
                    }
                    lineTop += rowH;
                }
                if (amounts) {
                    String amount = blank(visit.total()) ? "—" : visit.total();
                    float amountSize = fitSize(amount, bold, 11f, 180f);
                    float barTop = cardTop + height - 30f;
                    text(copy.lineTotal(), regular, 8.5f, LEFT + 104.8f + 14f, barTop + 9f, MUTED_R, MUTED_G, MUTED_B);
                    text(amount, bold, amountSize,
                            LEFT + 104.8f + 394f - 14f - width(amount, bold, amountSize),
                            barTop + 8f, INK_R, INK_G, INK_B);
                }
                if (first) {
                    String km = blank(visit.mileage()) ? "" : visitMileageLabel(visit.mileage());
                    String date = blank(visit.date()) ? "" : visit.date();
                    String[] parts = splitKmMile(km);
                    float railRight = 132f;
                    float railMax = railRight - LEFT;
                    if (!parts[0].isEmpty()) {
                        float kmSize = fitSize(parts[0], bold, 10f, railMax);
                        text(parts[0], bold, kmSize, railRight - width(parts[0], bold, kmSize), cardTop + 6f,
                                INK_R, INK_G, INK_B);
                    }
                    if (!parts[1].isEmpty()) {
                        float mileSize = fitSize(parts[1], bold, 9f, railMax);
                        text(parts[1], bold, mileSize, railRight - width(parts[1], bold, mileSize), cardTop + 18f,
                                INK_R, INK_G, INK_B);
                    }
                    if (!date.isEmpty()) {
                        float dateTop = parts[1].isEmpty() ? 24f : 31f;
                        text(date, regular, 7.5f, railRight - width(date, regular, 7.5f), cardTop + dateTop,
                                MUTED_R, MUTED_G, MUTED_B);
                    }
                }
                top = cardTop + height;
                index += take;
                first = false;
                if (take == 0) {
                    break;
                }
            }
        }

        private void cardShell(float x, float cardTop, float w, float h, boolean amountBar) throws IOException {
            stream.saveGraphicsState();
            traceRound(x, PAGE_H - cardTop - h, w, h, 8f);
            stream.clip();
            fill(x, PAGE_H - cardTop - h, w, h, 1f, 1f, 1f);
            if (amountBar) {
                fill(x, PAGE_H - cardTop - h, w, 30f, STRIP_R, STRIP_G, STRIP_B);
            }
            stream.restoreGraphicsState();
            stream.setStrokingColor(LINE_R, LINE_G, LINE_B);
            stream.setLineWidth(0.9f);
            traceRound(x, PAGE_H - cardTop - h, w, h, 8f);
            stream.stroke();
        }

        private void totalBar() throws IOException {
            if (!report.includeAmounts()) {
                return;
            }
            if (top + 78f > FLOW_LIMIT) {
                open(true);
            }
            top += 8f;
            float h = 61.7f;
            float y = PAGE_H - top - h;
            traceRound(LEFT, y, CONTENT_W, h, 14f);
            stream.setNonStrokingColor(INK_R, INK_G, INK_B);
            stream.fill();
            text(copy.grandTotal(), regular, 11f, LEFT + 20f, top + 24f, 1f, 1f, 1f);
            String amount = blank(report.grandTotal()) ? "—" : report.grandTotal();
            float size = fitSize(amount, bold, 22f, 250f);
            text(amount, bold, size, RIGHT - 20f - width(amount, bold, size), top + 18f, 1f, 1f, 1f);
            top += h;
        }

        private void centers() throws IOException {
            if (top + 40f > FLOW_LIMIT) {
                open(true);
            }
            top += 18f;
            String centersTitle = copy.centersTitle();
            float centersSize = fitSize(centersTitle, bold, 11f, CONTENT_W);
            text(centersTitle, bold, centersSize, LEFT, top, INK_R, INK_G, INK_B);
            top += 16f;
            if (report.centers().isEmpty()) {
                text(copy.empty(), regular, 10f, LEFT, top, INK_R, INK_G, INK_B);
                top += 16f;
                return;
            }
            float gap = 14.1f;
            float cardW = (CONTENT_W - gap) / 2f;
            List<DigitalHistoryReport.CenterBlock> centers = report.centers();
            for (int i = 0; i < centers.size(); i += 2) {
                DigitalHistoryReport.CenterBlock left = centers.get(i);
                DigitalHistoryReport.CenterBlock right = i + 1 < centers.size() ? centers.get(i + 1) : null;
                float h = Math.max(centerHeight(left, cardW), right == null ? 0 : centerHeight(right, cardW));
                if (top + h > FLOW_LIMIT) {
                    open(true);
                }
                centerCard(left, LEFT, top, cardW, h);
                if (right != null) {
                    centerCard(right, LEFT + cardW + gap, top, cardW, h);
                }
                top += h + 12f;
            }
        }

        private void centerCard(DigitalHistoryReport.CenterBlock center, float x, float cardTop, float w, float h)
                throws IOException {
            round(x, cardTop, w, h, 12f, 1f, 1f, 1f, true);
            float y = cardTop + 14f;
            text(blank(center.name()) ? copy.centerFallback() : center.name(), bold, 11f, x + 14.8f, y, INK_R, INK_G, INK_B);
            y += 20f;
            for (String line : centerLines(center)) {
                for (String wrapped : wrap(line, regular, 8.5f, w - 30f)) {
                    text(wrapped, regular, 8.5f, x + 14.8f, y, MUTED_R, MUTED_G, MUTED_B);
                    y += 13.1f;
                }
            }
            float statsTop = cardTop + h - 48f;
            hairline(x + 14.8f, statsTop, x + w - 14.8f);
            String visits = Integer.toString(center.visits());
            text(visits, bold, 9.5f, x + 14.8f, statsTop + 8f, INK_R, INK_G, INK_B);
            text(copy.visitWord(), regular, 7.5f, x + 14.8f, statsTop + 22f, MUTED_R, MUTED_G, MUTED_B);
            if (report.includeAmounts()) {
                String money = centerMoney(center.total());
                float moneySize = fitSize(money, bold, 9.5f, w * 0.55f);
                text(money, bold, moneySize, x + w - 14.8f - width(money, bold, moneySize), statsTop + 8f,
                        INK_R, INK_G, INK_B);
                String caption = copy.spent();
                text(caption, regular, 7.5f, x + w - 14.8f - width(caption, regular, 7.5f), statsTop + 22f,
                        MUTED_R, MUTED_G, MUTED_B);
            }
        }

        private float centerHeight(DigitalHistoryReport.CenterBlock center, float w) throws IOException {
            float lines = 0;
            for (String line : centerLines(center)) {
                lines += wrap(line, regular, 8.5f, w - 30f).size() * 13.1f;
            }
            return 14f + 20f + lines + 56f;
        }

        private List<String> centerLines(DigitalHistoryReport.CenterBlock center) {
            List<String> lines = new ArrayList<>();
            if (!blank(center.address())) {
                lines.add(center.address());
            }
            if (!blank(center.phone())) {
                String phone = center.phone().trim();
                lines.add(phone.toLowerCase(Locale.ROOT).startsWith("tel") ? phone : "Tel " + phone);
            }
            if (!blank(center.email())) {
                lines.add(center.email());
            }
            return lines;
        }

        private void verify() throws IOException {
            String lead = copy.verifyLead();
            float textW = CONTENT_W - 86f;
            float urlSize = fitSize(verifyUrl, regular, 8f, textW);
            List<String> body = wrap(copy.verifyBody(), regular, 7.5f, textW);
            float h = Math.max(96f, 56f + body.size() * 11.2f);
            if (top + 16f + h > FLOW_LIMIT) {
                open(true);
            }
            top += 6f;
            round(LEFT, top, CONTENT_W, h, 10f, 1f, 1f, 1f, true);
            float qrSize = 56f;
            float qrX = LEFT + 14f;
            float qrTop = top + 14f;
            stream.drawImage(qr, qrX, PAGE_H - qrTop - qrSize, qrSize, qrSize);
            link(qrX, qrTop, qrSize, qrSize);
            float textX = LEFT + 84f;
            text(copy.verifyTitle(), bold, 11f, textX, top + 12f, INK_R, INK_G, INK_B);
            text(lead, regular, 8.5f, textX, top + 28f, MUTED_R, MUTED_G, MUTED_B);
            text(verifyUrl, regular, urlSize, textX, top + 40f, MUTED_R, MUTED_G, MUTED_B);
            link(textX, top + 40f, width(verifyUrl, regular, urlSize), 12f);
            float y = top + 56f;
            for (String line : body) {
                text(line, regular, 7.5f, textX, y, MUTED_R, MUTED_G, MUTED_B);
                y += 11.2f;
            }
            top += h;
        }

        private void link(float x, float yTop, float w, float h) throws IOException {
            if (w <= 0f || h <= 0f || blank(verifyUrl)) {
                return;
            }
            PDAnnotationLink annotation = new PDAnnotationLink();
            annotation.setRectangle(new PDRectangle(x, PAGE_H - yTop - h, w, h));
            PDBorderStyleDictionary border = new PDBorderStyleDictionary();
            border.setWidth(0);
            annotation.setBorderStyle(border);
            PDActionURI action = new PDActionURI();
            action.setURI(verifyUrl);
            annotation.setAction(action);
            pages.get(pages.size() - 1).getAnnotations().add(annotation);
        }

        private void open(boolean continuation) throws IOException {
            closeStream();
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            pages.add(page);
            stream = new PDPageContentStream(document, page);
            lastDotPdfY = -1f;
            top = continuation ? FLOW_TOP : 0f;
            if (continuation) {
                miniHeader();
            }
        }

        private void miniHeader() throws IOException {
            fit(logoInk, LEFT, 30f, 70f, 16f, false);
            String identity = identity();
            if (!identity.isEmpty()) {
                float size = fitSize(identity, regular, 7.5f, CONTENT_W - 86f);
                text(identity, regular, size, RIGHT - width(identity, regular, size), 33.4f, INK_R, INK_G, INK_B);
            }
            hairline(LEFT, 54f, RIGHT);
            top = FLOW_TOP;
        }

        private void footers() throws IOException {
            int total = pages.size();
            String left = copy.footer(blank(report.reportNo()) ? "" : report.reportNo());
            for (int i = 0; i < total; i++) {
                try (PDPageContentStream footer = new PDPageContentStream(
                        document, pages.get(i), AppendMode.APPEND, true, true)) {
                    footer.setNonStrokingColor(MUTED_R, MUTED_G, MUTED_B);
                    footer.beginText();
                    footer.setFont(regular, 7.5f);
                    footer.newLineAtOffset(LEFT, 28f);
                    footer.showText(left);
                    footer.endText();
                    String right = copy.page(i + 1, total);
                    float w = width(right, regular, 7.5f);
                    footer.beginText();
                    footer.setFont(regular, 7.5f);
                    footer.newLineAtOffset(RIGHT - w, 28f);
                    footer.showText(right);
                    footer.endText();
                }
            }
        }

        private void closeStream() throws IOException {
            if (stream != null) {
                stream.close();
                stream = null;
            }
        }

        private void dot(float x, float pdfY, boolean repair) throws IOException {
            if (lastDotPdfY > 0f) {
                stream.setStrokingColor(0.75f, 0.77f, 0.80f);
                stream.setLineWidth(1f);
                stream.moveTo(x, lastDotPdfY);
                stream.lineTo(x, pdfY);
                stream.stroke();
            }
            if (repair) {
                disk(x, pdfY, 4.2f, ORANGE_R, ORANGE_G, ORANGE_B, true);
            } else {
                disk(x, pdfY, 4.2f, INK_R, INK_G, INK_B, false);
            }
            lastDotPdfY = pdfY;
        }

        private void disk(float cx, float cy, float r, float red, float green, float blue, boolean filled)
                throws IOException {
            traceCircle(cx, cy, r);
            if (filled) {
                stream.setNonStrokingColor(red, green, blue);
                stream.fill();
            } else {
                stream.setNonStrokingColor(1f, 1f, 1f);
                stream.setStrokingColor(red, green, blue);
                stream.setLineWidth(1.1f);
                stream.fillAndStroke();
            }
        }

        private void pin(float x, float pdfY) throws IOException {
            traceCircle(x + 3.2f, pdfY + 5.4f, 2.5f);
            stream.setNonStrokingColor(INK_R, INK_G, INK_B);
            stream.fill();
            stream.moveTo(x + 1.3f, pdfY + 4.2f);
            stream.lineTo(x + 3.2f, pdfY);
            stream.lineTo(x + 5.1f, pdfY + 4.2f);
            stream.closePath();
            stream.fill();
            traceCircle(x + 3.2f, pdfY + 5.5f, 1f);
            stream.setNonStrokingColor(1f, 1f, 1f);
            stream.fill();
        }

        private void icon(boolean wrench, float x, float pdfY) throws IOException {
            stream.setLineWidth(1.25f);
            stream.setLineCapStyle(1);
            stream.setLineJoinStyle(1);
            if (wrench) {
                stream.setStrokingColor(MUTED_R, MUTED_G, MUTED_B);
                stream.moveTo(x + 1.2f, pdfY + 1.2f);
                stream.lineTo(x + 5.4f, pdfY + 5.4f);
                stream.stroke();
                traceCircle(x + 6.3f, pdfY + 6.5f, 1.7f);
                stream.stroke();
            } else {
                stream.setStrokingColor(INK_R, INK_G, INK_B);
                stream.moveTo(x + 0.8f, pdfY + 3.6f);
                stream.lineTo(x + 3.1f, pdfY + 1.1f);
                stream.lineTo(x + 8f, pdfY + 7.2f);
                stream.stroke();
            }
        }

        private void round(float x, float yTop, float w, float h, float r,
                           float red, float green, float blue, boolean border) throws IOException {
            float y = PAGE_H - yTop - h;
            traceRound(x, y, w, h, r);
            stream.setNonStrokingColor(red, green, blue);
            if (border) {
                stream.setStrokingColor(LINE_R, LINE_G, LINE_B);
                stream.setLineWidth(0.9f);
                stream.fillAndStroke();
            } else {
                stream.fill();
            }
        }

        private void fill(float x, float y, float w, float h, float red, float green, float blue) throws IOException {
            stream.setNonStrokingColor(red, green, blue);
            stream.addRect(x, y, w, h);
            stream.fill();
        }

        private void hairline(float x1, float yTop, float x2) throws IOException {
            stream.setStrokingColor(LINE_R, LINE_G, LINE_B);
            stream.setLineWidth(0.6f);
            float y = PAGE_H - yTop;
            stream.moveTo(x1, y);
            stream.lineTo(x2, y);
            stream.stroke();
        }

        private void vline(float x, float yTop1, float yTop2) throws IOException {
            stream.setStrokingColor(LINE_R, LINE_G, LINE_B);
            stream.setLineWidth(0.7f);
            stream.moveTo(x, PAGE_H - yTop2);
            stream.lineTo(x, PAGE_H - yTop1);
            stream.stroke();
        }

        private void text(String value, PDFont font, float size, float x, float yTop,
                          float red, float green, float blue) throws IOException {
            if (blank(value)) {
                return;
            }
            raw(value, font, size, x, PAGE_H - yTop - ascent(font, size), red, green, blue);
        }

        private void raw(String value, PDFont font, float size, float x, float baseline,
                         float red, float green, float blue) throws IOException {
            if (blank(value)) {
                return;
            }
            stream.setNonStrokingColor(red, green, blue);
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(x, baseline);
            stream.showText(value);
            stream.endText();
        }

        private void fit(PDImageXObject image, float x, float yTop, float w, float h, boolean alignRight)
                throws IOException {
            float scale = Math.min(w / image.getWidth(), h / image.getHeight());
            float dw = image.getWidth() * scale;
            float dh = image.getHeight() * scale;
            float dx = alignRight ? x + w - dw : x + (w - dw) / 2f;
            float dy = yTop + (h - dh) / 2f;
            stream.drawImage(image, dx, PAGE_H - dy - dh, dw, dh);
        }

        private void traceRound(float x, float y, float w, float h, float r) throws IOException {
            float radius = Math.min(r, Math.min(w, h) / 2f);
            float k = 0.55228475f * radius;
            stream.moveTo(x + radius, y);
            stream.lineTo(x + w - radius, y);
            stream.curveTo(x + w - radius + k, y, x + w, y + radius - k, x + w, y + radius);
            stream.lineTo(x + w, y + h - radius);
            stream.curveTo(x + w, y + h - radius + k, x + w - radius + k, y + h, x + w - radius, y + h);
            stream.lineTo(x + radius, y + h);
            stream.curveTo(x + radius - k, y + h, x, y + h - radius + k, x, y + h - radius);
            stream.lineTo(x, y + radius);
            stream.curveTo(x, y + radius - k, x + radius - k, y, x + radius, y);
            stream.closePath();
        }

        private void traceCircle(float cx, float cy, float r) throws IOException {
            float k = 0.55228475f * r;
            stream.moveTo(cx + r, cy);
            stream.curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r);
            stream.curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy);
            stream.curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r);
            stream.curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy);
            stream.closePath();
        }

        private float ascent(PDFont font, float size) {
            if (font.getFontDescriptor() != null && font.getFontDescriptor().getAscent() > 0) {
                return font.getFontDescriptor().getAscent() / 1000f * size;
            }
            return size * 0.8f;
        }

        private float width(String value, PDFont font, float size) throws IOException {
            if (blank(value)) {
                return 0f;
            }
            return font.getStringWidth(value) / 1000f * size;
        }

        private float fitSize(String value, PDFont font, float size, float max) throws IOException {
            if (blank(value) || max <= 0f) {
                return size;
            }
            float w = width(value, font, size);
            if (w <= max) {
                return size;
            }
            return Math.max(6f, size * max / w);
        }

        private List<String> wrap(String value, PDFont font, float size, float max) throws IOException {
            String clean = (value == null ? "" : value).replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim();
            if (clean.isEmpty()) {
                return List.of();
            }
            List<String> rows = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String word : clean.split(" ")) {
                if (word.isEmpty()) {
                    continue;
                }
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (width(candidate, font, size) <= max) {
                    current.setLength(0);
                    current.append(candidate);
                    continue;
                }
                if (!current.isEmpty()) {
                    rows.add(current.toString());
                    current.setLength(0);
                }
                if (width(word, font, size) <= max) {
                    current.append(word);
                    continue;
                }
                String rest = word;
                while (!rest.isEmpty()) {
                    int cut = fitChars(rest, font, size, max);
                    if (cut >= rest.length()) {
                        current.append(rest);
                        break;
                    }
                    rows.add(rest.substring(0, cut));
                    rest = rest.substring(cut);
                }
            }
            if (!current.isEmpty()) {
                rows.add(current.toString());
            }
            return rows;
        }

        private int fitChars(String word, PDFont font, float size, float max) throws IOException {
            int low = 1;
            int high = word.length();
            while (low < high) {
                int mid = (low + high + 1) / 2;
                if (width(word.substring(0, mid), font, size) <= max) {
                    low = mid;
                } else {
                    high = mid - 1;
                }
            }
            return low;
        }

        private List<Spot> spots() {
            List<Spot> spots = new ArrayList<>();
            List<DigitalHistoryReport.VisitBlock> visits = report.visits();
            for (int i = 0; i < visits.size(); i++) {
                DigitalHistoryReport.VisitBlock visit = visits.get(i);
                LocalDate date = parseDay(visit.date());
                int km = kilometers(visit.mileage());
                if (date == null || km < 0) {
                    continue;
                }
                spots.add(new Spot(date, km, i));
            }
            spots.sort(Comparator.comparing(Spot::date).thenComparing(Comparator.comparingInt(Spot::order).reversed()));
            return spots;
        }

        private String average(List<Spot> spots) {
            if (spots.size() < 2) {
                return "";
            }
            Spot first = spots.get(0);
            Spot last = spots.get(spots.size() - 1);
            long days = ChronoUnit.DAYS.between(first.date(), last.date());
            if (days <= 0) {
                return "";
            }
            double months = days / 30.4375d;
            long perMonth = Math.round((last.km() - first.km()) / months);
            return copy.average(number(perMonth));
        }

        private String identity() {
            return join(join(report.brandModel(), report.plate()), report.vin());
        }

        private String centerMoney(String total) throws IOException {
            if (blank(total)) {
                return "—";
            }
            String manat = total.replace(" AZN", " ₼");
            try {
                bold.getStringWidth(manat);
                return manat;
            } catch (IllegalArgumentException ex) {
                return total;
            }
        }

        private PDImageXObject image(String name) throws IOException {
            return PDImageXObject.createFromByteArray(document, resource(name), name);
        }

        private PDImageXObject photo(byte[] data) {
            byte[] printable = pdfImage(data);
            if (printable == null) {
                return null;
            }
            try {
                return PDImageXObject.createFromByteArray(document, printable, "car");
            } catch (IOException | IllegalArgumentException ex) {
                return null;
            }
        }
    }

    /**
     * tr: PDFBox WebP (RIFF) basmaz. Araç fotoğrafı WebP ise JPEG'e çevrilir. Bozuksa null, rapor yine çıkar.
     * en: PDFBox does not print WebP (RIFF). A WebP car photo is turned into JPEG. A broken image is null and the report still prints.
     */
    static byte[] pdfImage(byte[] data) {
        if (data == null || data.length == 0) {
            return null;
        }
        if (!webp(data)) {
            return data;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
            if (image == null) {
                return null;
            }
            BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = rgb.createGraphics();
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            graphics.drawImage(image, 0, 0, null);
            graphics.dispose();
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
            if (!ImageIO.write(rgb, "jpg", jpeg) || jpeg.size() == 0) {
                return null;
            }
            return jpeg.toByteArray();
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static boolean webp(byte[] data) {
        return data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P';
    }

    private static boolean repair(DigitalHistoryReport.VisitBlock visit) {
        return visit.repair();
    }

    private static List<Row> rows(DigitalHistoryReport.VisitBlock visit) {
        List<Row> rows = new ArrayList<>();
        add(rows, visit.packageLines(), false);
        add(rows, visit.individualLines(), false);
        if (!blank(visit.inspectionNote())) {
            rows.add(new Row(visit.inspectionNote().trim(), "", visit.repair()));
        }
        add(rows, visit.inspectionLines(), true);
        add(rows, visit.plainLines(), false);
        return rows;
    }

    private static void add(List<Row> rows, List<String> lines, boolean wrench) {
        if (lines == null) {
            return;
        }
        for (String line : lines) {
            if (blank(line)) {
                continue;
            }
            int cut = line.indexOf(" · ");
            if (cut < 0) {
                rows.add(new Row(line.trim(), "", wrench));
            } else {
                rows.add(new Row(line.substring(0, cut).trim(), line.substring(cut + 3).trim(), wrench));
            }
        }
    }

    private static float rowHeight(Row row) {
        return row.detail().isEmpty() ? 20f : 22f;
    }

    private static String head(DigitalHistoryReport.VisitBlock visit) {
        return join(visit.centerName(), visit.address());
    }

    private static String join(String left, String right) {
        String a = left == null ? "" : left.trim();
        String b = right == null ? "" : right.trim();
        if (a.isEmpty()) {
            return b;
        }
        if (b.isEmpty()) {
            return a;
        }
        return a + " · " + b;
    }

    private static String number(long value) {
        String raw = DigitalHistoryFormat.km(value);
        return raw.endsWith(" km") ? raw.substring(0, raw.length() - 3) : raw;
    }

    private static String[] splitKmMile(String label) {
        if (blank(label)) {
            return new String[] {"", ""};
        }
        int split = label.indexOf('·');
        if (split < 0) {
            return new String[] {label.trim(), ""};
        }
        return new String[] {label.substring(0, split).trim(), label.substring(split + 1).trim()};
    }

    private static String visitMileageLabel(String kmLabel) {
        int km = kilometers(kmLabel);
        if (km < 0) {
            return kmLabel;
        }
        return DigitalHistoryFormat.kmAndMile(km, com.carland.carland_service.service.DistanceUnits.kmToMile(km));
    }

    private static int kilometers(String label) {
        if (label == null) {
            return -1;
        }
        String kmOnly = label;
        int split = label.indexOf('·');
        if (split >= 0) {
            kmOnly = label.substring(0, split);
        }
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < kmOnly.length(); i++) {
            char c = kmOnly.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        if (digits.isEmpty()) {
            return -1;
        }
        try {
            return Integer.parseInt(digits.toString());
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static LocalDate parseDay(String label) {
        if (blank(label)) {
            return null;
        }
        try {
            return LocalDate.parse(label.trim(), DAY);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * tr: Şəkil kəsilmir. En 258-dir, hündürlük şəklin öz nisbətidir.
     *     Sahə şəkildən 6 punkt böyükdür. Kartlar ən çox 16 punkt aşağı düşür.
     * en: The photo is not cropped. Width stays 258 and the height follows the photo.
     *     The slot is 6 points taller than the photo. Cards move down by at most 16 points.
     */
    static PhotoBox photoBox(float imgW, float imgH) {
        float left = 289f;
        float top = 107.7f;
        float maxW = 258.1f;
        float pad = 6f;
        float cardTop = 263.2f;
        float maxDrop = 16f;
        if (imgW <= 0f || imgH <= 0f) {
            return PhotoBox.empty();
        }
        float maxH = cardTop + maxDrop - pad - top;
        float scale = Math.min(maxW / imgW, maxH / imgH);
        float dw = imgW * scale;
        float dh = imgH * scale;
        float drop = Math.max(0f, top + dh + pad - cardTop);
        return new PhotoBox(left + maxW - dw, top, dw, dh, drop);
    }

    record PhotoBox(float x, float y, float w, float h, float drop) {
        static PhotoBox empty() {
            return new PhotoBox(289f, 107.7f, 0f, 0f, 0f);
        }
    }

    private record Spot(LocalDate date, int km, int order) {
    }

    private record Row(String name, String detail, boolean wrench) {
    }
}
