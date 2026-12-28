package com.shadiwaley.server.crm.recommendation.application.service;

import com.shadiwaley.server.crm.recommendation.dto.PrivacySafeCandidateCardData;
import org.springframework.stereotype.Component;

import java.text.NumberFormat;
import java.util.Locale;

@Component
public class RecommendationMessageBuilder {

    public static final String DEFAULT_GREETING =
            "Assalamu Alaikum wa Rahmatullah.\nHere is a compatible matrimonial profile for your kind consideration from Shadiwaley CRM Matchmaking:";

    public static final int MAX_INTRO_LENGTH = 500;

    public String buildMessage(PrivacySafeCandidateCardData cardData, String customIntroduction) {
        if (cardData == null) {
            throw new IllegalArgumentException("Candidate card data must not be null");
        }

        String introduction = sanitizeIntroduction(customIntroduction);
        if (introduction.isBlank()) {
            introduction = DEFAULT_GREETING;
        }

        StringBuilder sb = new StringBuilder();
        sb.append(introduction).append("\n\n");
        sb.append("📋 *MATRIMONIAL PROFILE SUMMARY*\n");
        sb.append("━━━━━━━━━━━━━━━━━━━━\n");

        if (cardData.getDisplayId() != null) {
            sb.append("• *Profile ID:* ").append(cardData.getDisplayId()).append("\n");
        }
        if (cardData.getCandidateFirstName() != null) {
            sb.append("• *First Name:* ").append(cardData.getCandidateFirstName()).append("\n");
        }

        // Age & Height
        String ageStr = cardData.getAge() != null ? cardData.getAge() + " yrs" : null;
        String heightStr = formatHeight(cardData.getHeightCm());
        if (ageStr != null && heightStr != null) {
            sb.append("• *Age & Height:* ").append(ageStr).append(" • ").append(heightStr).append("\n");
        } else if (ageStr != null) {
            sb.append("• *Age:* ").append(ageStr).append("\n");
        } else if (heightStr != null) {
            sb.append("• *Height:* ").append(heightStr).append("\n");
        }

        // Location
        String location = formatLocation(cardData.getDistrict(), cardData.getState());
        if (location != null) {
            sb.append("• *Location:* ").append(location).append("\n");
        }

        // Religion / Maslak
        if (cardData.getMaslak() != null && !cardData.getMaslak().isBlank()) {
            sb.append("• *Maslak / Sect:* ").append(cardData.getMaslak()).append("\n");
        }

        // Caste / Community
        if (cardData.getCaste() != null && !cardData.getCaste().isBlank()) {
            sb.append("• *Community / Caste:* ").append(cardData.getCaste()).append("\n");
        }

        // Education
        if (cardData.getEducation() != null && !cardData.getEducation().isBlank()) {
            sb.append("• *Education:* ").append(cardData.getEducation()).append("\n");
        }

        // Profession
        String profession = formatProfession(cardData.getProfessionType(), cardData.getProfessionTitle());
        if (profession != null) {
            sb.append("• *Profession:* ").append(profession).append("\n");
        }

        // Monthly Income
        if (cardData.getMonthlyIncome() != null && cardData.getMonthlyIncome() > 0) {
            NumberFormat formatter = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
            formatter.setMaximumFractionDigits(0);
            sb.append("• *Monthly Income:* ").append(formatter.format(cardData.getMonthlyIncome())).append(" / month\n");
        }

        // Marital Status
        if (cardData.getMaritalStatus() != null && !cardData.getMaritalStatus().isBlank()) {
            sb.append("• *Marital Status:* ").append(cardData.getMaritalStatus().replace("_", " ")).append("\n");
        }

        // Family Type
        if (cardData.getFamilyType() != null && !cardData.getFamilyType().isBlank()) {
            sb.append("• *Family Setup:* ").append(cardData.getFamilyType()).append("\n");
        }

        sb.append("━━━━━━━━━━━━━━━━━━━━\n");

        // Photo notice
        if (cardData.isPhotoAuthorized()) {
            sb.append("📷 *Photo:* Verified photo card attached.\n\n");
        } else {
            String reason = cardData.getPhotoOmissionReason() != null ? cardData.getPhotoOmissionReason() : "Withheld per Family Parda Policy";
            sb.append("📷 *Photo:* [").append(reason).append("]\n\n");
        }

        // Trust & next step guidance
        sb.append("🔒 *Privacy & Verified Process:*\n");
        sb.append("This profile has been verified by the Shadiwaley CRM Team. If you are interested, please reply back to your CRM agent so we can coordinate formal Wali consent and next steps inshaAllah.");

        return sb.toString();
    }

    public String sanitizeIntroduction(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String cleaned = input.replaceAll("[\\p{Cntrl}&&[^\r\n\t]]", "").trim();
        if (cleaned.length() > MAX_INTRO_LENGTH) {
            cleaned = cleaned.substring(0, MAX_INTRO_LENGTH).trim();
        }
        return cleaned;
    }

    private String formatHeight(Integer heightCm) {
        if (heightCm == null || heightCm <= 0) return null;
        double totalInches = heightCm / 2.54;
        int feet = (int) (totalInches / 12);
        int inches = (int) Math.round(totalInches % 12);
        if (inches == 12) {
            feet++;
            inches = 0;
        }
        return String.format("%d'%d\" (%d cm)", feet, inches, heightCm);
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

    private String formatProfession(String professionType, String professionTitle) {
        if (professionTitle != null && !professionTitle.isBlank() && professionType != null && !professionType.isBlank()) {
            return professionTitle + " (" + professionType + ")";
        } else if (professionTitle != null && !professionTitle.isBlank()) {
            return professionTitle;
        } else if (professionType != null && !professionType.isBlank()) {
            return professionType;
        }
        return null;
    }
}

