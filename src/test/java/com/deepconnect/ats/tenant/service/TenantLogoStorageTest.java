package com.deepconnect.ats.tenant.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static com.deepconnect.ats.tenant.service.TenantLogoStorage.ImageType.*;

class TenantLogoStorageTest {
    @TempDir Path root;
    TenantLogoStorage storage;

    @Test
    void buildsSharedPublicUrlsAndRejectsInvalidPaths() {
        String name = "12345678-1234-1234-1234-123456789abc.png";
        assertEquals("/api/public/tenant-logos/" + name, TenantLogoStorage.publicUrl(name, ""));
        assertEquals("https://cdn.example.com/api/public/tenant-logos/" + name,
            TenantLogoStorage.publicUrl(name, "https://cdn.example.com/"));
        assertNull(TenantLogoStorage.publicUrl(null, ""));
        assertThrows(RuntimeException.class, () -> TenantLogoStorage.publicUrl("../logo.png", ""));
        assertThrows(IllegalArgumentException.class, () -> TenantLogoStorage.publicUrl(name, "javascript:alert(1)"));
    }

    @BeforeEach
    void setUp() {
        storage = new TenantLogoStorage(root.toString());
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private MockMultipartFile raster(String name, String format, int width, int height) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, output));
        return new MockMultipartFile("logo", name, "image/" + format, output.toByteArray());
    }

    private MockMultipartFile svg(String content) {
        return new MockMultipartFile("logo", "logo.svg", "image/svg+xml", content.getBytes(StandardCharsets.UTF_8));
    }

    private void complete(int status) {
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(status));
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();
    }

    @Test
    void acceptsBoundaryAndDeletesReplacementOnlyAfterCommit() throws Exception {
        String old = storage.store(raster("logo.png", "png", 200, 200), null, JOB_POSTING);
        complete(TransactionSynchronization.STATUS_COMMITTED);
        String next = storage.store(raster("logo.jpg", "jpg", 64, 64), old, JOB_POSTING);
        assertTrue(Files.exists(storage.getPath(old)));
        assertTrue(Files.exists(storage.getPath(next)));
        complete(TransactionSynchronization.STATUS_COMMITTED);
        assertFalse(Files.exists(root.resolve("tenant-logos").resolve(old)));
        assertTrue(Files.exists(storage.getPath(next)));
    }

    @Test
    void rollbackRemovesNewLogoAndKeepsPrevious() throws Exception {
        String old = storage.store(raster("logo.png", "png", 64, 64), null, JOB_POSTING);
        complete(TransactionSynchronization.STATUS_COMMITTED);
        String next = storage.store(raster("logo.png", "png", 64, 64), old, JOB_POSTING);
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertTrue(Files.exists(storage.getPath(old)));
        assertFalse(Files.exists(root.resolve("tenant-logos").resolve(next)));
    }

    @Test
    void rejectsOversizeWrongTypeAndInvalidContent() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("large.png", "png", 201, 201), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("wrong.jpg", "png", 64, 64), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("logo", "x.png", "image/png", new byte[500 * 1024 + 1]), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("logo", "x.gif", "image/gif", new byte[]{1}), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("logo", "x.jpg", "image/jpeg", new byte[]{1, 2}), null, JOB_POSTING));
    }

    @Test
    void acceptsExactSizeLimitAndRejectsOneByteMore() {
        String start = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"64\" height=\"64\">";
        String end = "</svg>";
        String content = start + " ".repeat(500 * 1024 - start.length() - end.length()) + end;
        assertDoesNotThrow(() -> storage.store(svg(content), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(content + " "), null, JOB_POSTING));
        String bannerStart = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"1400\" height=\"300\">";
        String banner = bannerStart + " ".repeat(2 * 1024 * 1024 - bannerStart.length() - end.length()) + end;
        assertDoesNotThrow(() -> storage.store(svg(banner), null, BANNER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(banner + " "), null, BANNER));
    }

    @Test
    void emailBannerEnforcesExactSizeAndDimensionLimits() throws Exception {
        for (var type : new TenantLogoStorage.ImageType[] { EMAIL_HEADER_BANNER, EMAIL_FOOTER_BANNER }) {
            assertDoesNotThrow(() -> storage.store(raster("banner.png", "png", 150, 50), null, type));
            assertDoesNotThrow(() -> storage.store(raster("banner.png", "png", 400, 120), null, type));
            assertDoesNotThrow(() -> storage.store(raster("banner.png", "png", 600, 250), null, type));
            for (int[] size : new int[][] {{149, 50}, {601, 50}, {150, 49}, {150, 251}})
                assertThrows(IllegalArgumentException.class, () -> storage.store(raster("banner.png", "png", size[0], size[1]), null, type));
            assertDoesNotThrow(() -> storage.store(svg("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 150 50\"/>"), null, type));
            assertThrows(IllegalArgumentException.class, () -> storage.store(svg("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 149 50\"/>"), null, type));
            assertThrows(IllegalArgumentException.class, () -> storage.store(svg("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 150 49\"/>"), null, type));
            String start = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"150\" height=\"50\">";
            String end = "</svg>";
            String content = start + " ".repeat(500 * 1024 - start.length() - end.length()) + end;
            assertDoesNotThrow(() -> storage.store(svg(content), null, type));
            assertThrows(IllegalArgumentException.class, () -> storage.store(svg(content + " "), null, type));
        }
    }

    @Test
    void validatesSvgDimensionsAndUnsafeContent() {
        String prefix = "<svg xmlns=\"http://www.w3.org/2000/svg\" ";
        String valid = storage.store(svg(prefix + "width=\"200\" height=\"200\"><style>.a{fill:red}</style><rect class=\"a\" width=\"10\" height=\"10\"/></svg>"), null, JOB_POSTING);
        assertTrue(Files.exists(storage.getPath(valid)));
        assertDoesNotThrow(() -> storage.store(svg(prefix + "viewBox=\"0 0 200 200\"/>"), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "width=\"141\" height=\"64\"/>"), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "height=\"500\" viewBox=\"0 0 1 1\"/>"), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "width=\"64\" height=\"64\"><script>alert(1)</script></svg>"), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "width=\"64\" height=\"64\"><image href=\"https://example.com/a.png\"/></svg>"), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg("<!DOCTYPE svg [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>" + prefix + "width=\"64\" height=\"64\">&x;</svg>"), null, JOB_POSTING));
    }

    @Test
    void checksAllImageDimensionBoundaries() throws Exception {
        assertDoesNotThrow(() -> storage.store(raster("x.png", "png", 60, 20), null, HEADER));
        assertDoesNotThrow(() -> storage.store(raster("x.png", "png", 141, 45), null, HEADER));
        assertDoesNotThrow(() -> storage.store(raster("x.png", "png", 150, 45), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", 59, 20), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", 60, 19), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", 151, 45), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", 150, 46), null, HEADER));
        assertDoesNotThrow(() -> storage.store(raster("x.png", "png", 1400, 300), null, BANNER));
        assertDoesNotThrow(() -> storage.store(raster("x.png", "png", 1500, 350), null, BANNER));
        assertDoesNotThrow(() -> storage.store(raster("x.png", "png", 1500, 500), null, BANNER));
        for (int[] size : new int[][] {{1399, 300}, {1501, 300}, {1400, 299}, {1400, 501}}) {
            assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", size[0], size[1]), null, BANNER));
        }

        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", 63, 63), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", 64, 65), null, JOB_POSTING));
    }

    @Test
    void menubarLogoUsesHeaderLimitsAndKeepsFilesIndependent() throws Exception {
        var image = raster("logo.png", "png", 150, 45);
        String header = storage.store(image, null, HEADER);
        String menubar = storage.store(image, null, MENUBAR);
        complete(TransactionSynchronization.STATUS_COMMITTED);
        String replacement = storage.store(raster("logo.png", "png", 60, 20), menubar, MENUBAR);
        complete(TransactionSynchronization.STATUS_COMMITTED);
        assertTrue(Files.exists(storage.getPath(header)));
        assertTrue(Files.exists(storage.getPath(replacement)));
        assertFalse(Files.exists(root.resolve("tenant-logos").resolve(menubar)));
        assertThrows(IllegalArgumentException.class, () -> storage.store(raster("x.png", "png", 151, 45), null, MENUBAR));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("logo", "x.png", "image/png", new byte[500 * 1024 + 1]), null, MENUBAR));
        assertDoesNotThrow(() -> storage.store(svg("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 294.78 100\"/>"), null, MENUBAR));
    }

    @Test
    void advancedImagesEnforceDimensionsAndFileSizes() throws Exception {
            assertDoesNotThrow(() -> storage.store(raster("icon.png", "png", 100, 100), null, FAVICON));
            assertThrows(IllegalArgumentException.class, () -> storage.store(raster("icon.png", "png", 101, 101), null, FAVICON));
            assertThrows(IllegalArgumentException.class, () -> storage.store(raster("icon.png", "png", 50, 51), null, FAVICON));
            assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("favicon", "icon.png", "image/png", new byte[256 * 1024 + 1]), null, FAVICON));
            String start = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" height=\"100\">";
            String end = "</svg>";
            String icon = start + " ".repeat(256 * 1024 - start.length() - end.length()) + end;
            assertDoesNotThrow(() -> storage.store(svg(icon), null, FAVICON));
            assertThrows(IllegalArgumentException.class, () -> storage.store(svg(icon + " "), null, FAVICON));
            assertDoesNotThrow(() -> storage.store(raster("sidebar.png", "png", 700, 800), null, LOGIN_SIDEBAR));
            assertDoesNotThrow(() -> storage.store(raster("sidebar.png", "png", 800, 900), null, LOGIN_SIDEBAR));
            assertDoesNotThrow(() -> storage.store(svg("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 700 800\"/>"), null, LOGIN_SIDEBAR));
            assertThrows(IllegalArgumentException.class, () -> storage.store(svg("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"801\" height=\"900\"/>"), null, LOGIN_SIDEBAR));
            for (int[] size : new int[][] {{699, 800}, {801, 800}, {700, 799}, {700, 901}})
                assertThrows(IllegalArgumentException.class, () -> storage.store(raster("sidebar.png", "png", size[0], size[1]), null, LOGIN_SIDEBAR));
            assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("sidebar", "sidebar.png", "image/png", new byte[2 * 1024 * 1024 + 1]), null, LOGIN_SIDEBAR));
    }

    @Test
    void rejectsIcoUploads() {
        assertThrows(IllegalArgumentException.class, () -> storage.store(
                new MockMultipartFile("favicon", "icon.ico", "image/x-icon", new byte[] {1}), null, FAVICON));
    }

    @Test
    void deletingAdvancedImagesWaitsForCommit() throws Exception {
        String icon = storage.store(raster("icon.png", "png", 32, 32), null, FAVICON);
        complete(TransactionSynchronization.STATUS_COMMITTED);
        Path path = storage.getPath(icon);
        storage.deleteAfterCommit(icon);
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertTrue(Files.exists(path));
        storage.deleteAfterCommit(icon);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertFalse(Files.exists(path));
    }

    @Test
    void scalesViewBoxOnlyHeaderSvgAndPersistsPixelDimensions() throws Exception {
        String content = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 294.78 100\"><path d=\"M0 0\"/></svg>";
        String name = storage.store(svg(content), null, HEADER);
        var root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(storage.getPath(name).toFile()).getDocumentElement();
        double width = Double.parseDouble(root.getAttribute("width"));
        double height = Double.parseDouble(root.getAttribute("height"));
        assertTrue(width >= 60 && width <= 150);
        assertEquals(45.0, height, 0.000001);
        assertEquals(294.78 / 100, width / height, 0.000001);
        assertEquals("0 0 294.78 100", root.getAttribute("viewBox"));
    }

    @Test
    void rejectsUnscalableAndUnsafeHeaderSvgsAndPreservesExplicitDimensionRules() {
        String prefix = "<svg xmlns=\"http://www.w3.org/2000/svg\" ";
        assertDoesNotThrow(() -> storage.store(svg(prefix + "width=\"150\" height=\"40\"/>"), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "width=\"151\" height=\"40\"/>"), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "viewBox=\"0 0 1000 1\"/>"), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "viewBox=\"0 0 0 100\"/>"), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "width=\"200\" height=\"40\"/>"), null, HEADER));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "viewBox=\"0 0 294.78 100\"><script>alert(1)</script></svg>"), null, HEADER));
    }

    @Test
    void fitsViewBoxOnlyJobLogoInSquareWithoutDistortingArtwork() throws Exception {
        String content = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 292.89 100\" preserveAspectRatio=\"none\"><path d=\"M0 0\"/></svg>";
        String name = storage.store(svg(content), null, JOB_POSTING);
        var root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(storage.getPath(name).toFile()).getDocumentElement();
        assertEquals(200.0, Double.parseDouble(root.getAttribute("width")));
        assertEquals(200.0, Double.parseDouble(root.getAttribute("height")));
        assertEquals("0 0 292.89 100", root.getAttribute("viewBox"));
        assertEquals("xMidYMid meet", root.getAttribute("preserveAspectRatio"));
    }

    @Test
    void rejectsInvalidViewBoxAndExplicitNonSquareJobLogo() {
        String prefix = "<svg xmlns=\"http://www.w3.org/2000/svg\" ";
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "viewBox=\"0 0 0 100\"/>"), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "width=\"200\" height=\"100\" viewBox=\"0 0 200 100\"/>"), null, JOB_POSTING));
        assertThrows(IllegalArgumentException.class, () -> storage.store(svg(prefix + "viewBox=\"0 0 292.89 100\"><script>alert(1)</script></svg>"), null, JOB_POSTING));
    }
}
