package com.shadiwaley.server.crm.recommendation.application.service;

import com.shadiwaley.server.crm.recommendation.dto.PrivacySafeCandidateCardData;
import com.shadiwaley.server.media.application.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecommendationCardGeneratorService {

    @Autowired(required = false)
    private final FileStorageService fileStorageService;

    // Dimensions
    private static final int WIDTH = 800;
    private static final int HEIGHT = 1050;

    // Colors
    private static final Color COLOR_BG = new Color(250, 248, 244);
    private static final Color COLOR_HEADER = new Color(13, 92, 58); // Islamic deep emerald
    private static final Color COLOR_GOLD = new Color(212, 175, 55);
    private static final Color COLOR_CARD_BOX = Color.WHITE;
    private static final Color COLOR_BOX_BORDER = new Color(225, 220, 212);
    private static final Color COLOR_TEXT_PRIMARY = new Color(26, 32, 44);
    private static final Color COLOR_TEXT_MUTED = new Color(74, 85, 104);
    private static final Color COLOR_LABEL = new Color(113, 128, 150);

    public byte[] generateCard(PrivacySafeCandidateCardData cardData) {
        if (cardData == null) {
            throw new IllegalArgumentException("Card data must not be null");
        }

        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();

        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            // 1. Background
            g.setColor(COLOR_BG);
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 2. Top Header
            g.setColor(COLOR_HEADER);
            g.fillRect(0, 0, WIDTH, 120);

            // Gold accent stripe
            g.setColor(COLOR_GOLD);
            g.fillRect(0, 116, WIDTH, 5);

            // Header Text
            g.setColor(Color.WHITE);
            g.setFont(new Font("Serif", Font.BOLD, 32));
            drawCenteredString(g, "SHADIWALEY", WIDTH, 50);

            g.setFont(new Font("SansSerif", Font.BOLD, 12));
            g.setColor(COLOR_GOLD);
            drawCenteredString(g, "ASSISTED MATRIMONIAL SERVICES • VERIFIED RECOMMENDATION", WIDTH, 80);

            if (cardData.getDisplayId() != null) {
                g.setFont(new Font("SansSerif", Font.PLAIN, 12));
                g.setColor(Color.WHITE);
                drawCenteredString(g, "Profile Ref: " + cardData.getDisplayId(), WIDTH, 102);
            }

            // 3. Photo or Parda Shield Container
            int photoBoxY = 145;
            int photoBoxSize = 220;
            int photoBoxX = (WIDTH - photoBoxSize) / 2;

            boolean photoDrawn = false;
            if (cardData.isPhotoAuthorized() && cardData.getPhotoStorageKey() != null && fileStorageService != null) {
                try {
                    byte[] photoBytes = fileStorageService.load(cardData.getPhotoStorageKey());
                    if (photoBytes != null && photoBytes.length > 0) {
                        BufferedImage photoImg = ImageIO.read(new ByteArrayInputStream(photoBytes));
                        if (photoImg != null) {
                            // Rounded frame
                            Shape clip = new RoundRectangle2D.Float(photoBoxX, photoBoxY, photoBoxSize, photoBoxSize, 20, 20);
                            g.setClip(clip);
                            g.drawImage(photoImg, photoBoxX, photoBoxY, photoBoxSize, photoBoxSize, null);
                            g.setClip(null);

                            // Border
                            g.setColor(COLOR_GOLD);
                            g.setStroke(new BasicStroke(3));
                            g.drawRoundRect(photoBoxX, photoBoxY, photoBoxSize, photoBoxSize, 20, 20);
                            photoDrawn = true;
                        }
                    }
                } catch (Exception e) {
                    log.warn("Failed to load or render candidate profile photo: {}", e.getMessage());
                }
            }

            if (!photoDrawn) {
                // Parda Protected Elegant Badge
                g.setColor(new Color(243, 247, 244));
                g.fillRoundRect(photoBoxX, photoBoxY, photoBoxSize, photoBoxSize, 20, 20);
                g.setColor(COLOR_HEADER);
                g.setStroke(new BasicStroke(2));
                g.drawRoundRect(photoBoxX, photoBoxY, photoBoxSize, photoBoxSize, 20, 20);

                // Shield / Icon Representation
                g.setColor(COLOR_HEADER);
                g.setFont(new Font("SansSerif", Font.BOLD, 22));
                drawCenteredString(g, "[ PARDA POLICY ]", WIDTH, photoBoxY + 85);

                g.setFont(new Font("SansSerif", Font.BOLD, 13));
                g.setColor(COLOR_GOLD);
                drawCenteredString(g, "PHOTO WITHHELD", WIDTH, photoBoxY + 115);

                g.setFont(new Font("SansSerif", Font.PLAIN, 11));
                g.setColor(COLOR_TEXT_MUTED);
                drawCenteredString(g, "Shareable upon mutual accept", WIDTH, photoBoxY + 140);
                drawCenteredString(g, "& Wali authorization", WIDTH, photoBoxY + 160);
            }

            // 4. Details Card Container
            int detailsY = 390;
            int detailsWidth = 720;
            int detailsHeight = 540;
            int detailsX = (WIDTH - detailsWidth) / 2;

            g.setColor(COLOR_CARD_BOX);
            g.fillRoundRect(detailsX, detailsY, detailsWidth, detailsHeight, 18, 18);
            g.setColor(COLOR_BOX_BORDER);
            g.setStroke(new BasicStroke(1));
            g.drawRoundRect(detailsX, detailsY, detailsWidth, detailsHeight, 18, 18);

            // Candidate Name & Key Highlight
            int textY = detailsY + 45;
            g.setColor(COLOR_HEADER);
            g.setFont(new Font("Serif", Font.BOLD, 26));
            String name = cardData.getCandidateFirstName() != null ? cardData.getCandidateFirstName() : "Candidate Profile";
            g.drawString(name, detailsX + 35, textY);

            g.setColor(COLOR_LABEL);
            g.setFont(new Font("SansSerif", Font.PLAIN, 12));
            if (cardData.getDisplayId() != null) {
                g.drawString("ID: " + cardData.getDisplayId(), detailsX + detailsWidth - 120, textY - 5);
            }

            // Separator
            textY += 20;
            g.setColor(COLOR_BOX_BORDER);
            g.drawLine(detailsX + 35, textY, detailsX + detailsWidth - 35, textY);

            // Two-column profile facts
            textY += 35;
            int col1X = detailsX + 35;
            int col2X = detailsX + 380;
            int lineSpacing = 44;

            // Fact 1: Age & Height
            String ageStr = cardData.getAge() != null ? cardData.getAge() + " Years" : "Not specified";
            String heightStr = cardData.getHeightCm() != null ? cardData.getHeightCm() + " cm" : "";
            drawFact(g, col1X, textY, "Age & Height", ageStr + (heightStr.isEmpty() ? "" : " • " + heightStr));

            // Fact 2: Location
            String location = formatLocation(cardData.getDistrict(), cardData.getState());
            drawFact(g, col2X, textY, "Location", location != null ? location : "Not specified");

            textY += lineSpacing;

            // Fact 3: Religious Background / Maslak
            drawFact(g, col1X, textY, "Maslak / Sect", cardData.getMaslak() != null ? cardData.getMaslak() : "Not specified");

            // Fact 4: Community / Caste
            drawFact(g, col2X, textY, "Community / Caste", cardData.getCaste() != null ? cardData.getCaste() : "Not specified");

            textY += lineSpacing;

            // Fact 5: Education
            drawFact(g, col1X, textY, "Education", cardData.getEducation() != null ? cardData.getEducation() : "Not specified");

            // Fact 6: Profession
            String prof = cardData.getProfessionTitle() != null ? cardData.getProfessionTitle() : cardData.getProfessionType();
            drawFact(g, col2X, textY, "Profession", prof != null ? prof : "Not specified");

            textY += lineSpacing;

            // Fact 7: Marital Status
            String marital = cardData.getMaritalStatus() != null ? cardData.getMaritalStatus().replace("_", " ") : "Not specified";
            drawFact(g, col1X, textY, "Marital Status", marital);

            // Fact 8: Family Setup
            drawFact(g, col2X, textY, "Family Type", cardData.getFamilyType() != null ? cardData.getFamilyType() : "Not specified");

            textY += lineSpacing + 15;

            // Notice Box inside details
            int noticeY = textY;
            g.setColor(new Color(248, 247, 244));
            g.fillRoundRect(col1X, noticeY, detailsWidth - 70, 75, 12, 12);
            g.setColor(new Color(230, 224, 215));
            g.drawRoundRect(col1X, noticeY, detailsWidth - 70, 75, 12, 12);

            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(COLOR_HEADER);
            g.drawString("VERIFIED & CONFIDENTIAL NOTICE", col1X + 16, noticeY + 25);

            g.setFont(new Font("SansSerif", Font.PLAIN, 11));
            g.setColor(COLOR_TEXT_MUTED);
            g.drawString("This recommendation card contains verified details for private family evaluation.", col1X + 16, noticeY + 45);
            g.drawString("Direct contact details are shared only upon mutual accept & Wali authorization.", col1X + 16, noticeY + 62);

            // 5. Footer
            int footerY = HEIGHT - 40;
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            g.setColor(COLOR_LABEL);
            drawCenteredString(g, "SHADIWALEY • ISLAMIC MATRIMONIAL PLATFORM", WIDTH, footerY);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, "PNG", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            log.error("Error generating recommendation PNG card", e);
            throw new IllegalStateException("Failed to render recommendation profile card", e);
        } finally {
            g.dispose();
        }
    }

    private void drawFact(Graphics2D g, int x, int y, String label, String value) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g.setColor(COLOR_LABEL);
        g.drawString(label.toUpperCase(), x, y);

        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.setColor(COLOR_TEXT_PRIMARY);
        g.drawString(truncateString(value, 32), x, y + 18);
    }

    private void drawCenteredString(Graphics2D g, String text, int width, int y) {
        FontMetrics fm = g.getFontMetrics();
        int x = (width - fm.stringWidth(text)) / 2;
        g.drawString(text, x, y);
    }

    private String truncateString(String s, int maxLen) {
        if (s == null) return "";
        if (s.length() <= maxLen) return s;
        return s.substring(0, maxLen - 2) + "..";
    }

    private String formatLocation(String district, String state) {
        if (district != null && !district.isBlank() && state != null && !state.isBlank()) {
            return district + ", " + state;
        } else if (district != null && !district.isBlank()) {
            return district;
        } else if (state != null && !state.isBlank()) {
            return state;
        }
        return null;
    }
}

