package com.example.umrenthub;

import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * M2 AI listing assistant (FR2.1 + FR2.2).
 *
 * 1. Google ML Kit's on-device image labeling model looks at the photo and returns
 *    general labels with a confidence score (e.g. "Suit 0.91", "Sleeve 0.78").
 * 2. We map those labels onto UM ReLoop's 5 categories by keyword and add up the
 *    confidence per category -> the highest scoring category is the suggestion (FR2.1).
 * 3. A draft title and description are generated from the detected labels (FR2.2).
 *
 * Runs fully offline on the phone. The time taken is logged for NFR1 (target < 2 s).
 */
public class ItemClassifier {

    /** What the AI suggests for one photo. category is null if nothing matched. */
    public static class Result {
        public final String category;
        public final float confidence;          // 0..1, best matching label for that category
        public final List<String> labels;       // everything ML Kit detected
        public final String suggestedTitle;
        public final String suggestedDescription;
        public final long elapsedMs;

        Result(String category, float confidence, List<String> labels,
               String suggestedTitle, String suggestedDescription, long elapsedMs) {
            this.category = category;
            this.confidence = confidence;
            this.labels = labels;
            this.suggestedTitle = suggestedTitle;
            this.suggestedDescription = suggestedDescription;
            this.elapsedMs = elapsedMs;
        }
    }

    // Keywords (ML Kit label words, lower case) for each UM ReLoop category
    private static final Map<String, Set<String>> KEYWORDS = new LinkedHashMap<>();
    // One-line use case per category, used in the generated description
    private static final Map<String, String> USE_CASE = new HashMap<>();

    static {
        KEYWORDS.put("Formal & Attire", words(
                "suit", "jacket", "blazer", "tie", "dress", "shirt", "jeans", "shoe", "shoes",
                "sneakers", "clothing", "coat", "gown", "hat", "cap", "glasses", "sunglasses",
                "necklace", "handbag", "outerwear", "sleeve", "collar", "tuxedo", "uniform", "scarf"));
        KEYWORDS.put("Academic & Stationery", words(
                "book", "paper", "pen", "pencil", "calculator", "notebook", "document", "comics",
                "poster", "ruler", "stationery", "newspaper", "textbook", "handwriting", "menu"));
        KEYWORDS.put("Tech & Gadgets", words(
                "computer", "laptop", "phone", "mobile phone", "electronic device", "gadget",
                "keyboard", "mouse", "television", "monitor", "cable", "headphones", "remote control",
                "screen", "tablet computer", "tablet", "charger", "speaker", "projector", "printer"));
        KEYWORDS.put("Media & Creative", words(
                "camera", "lens", "guitar", "musical instrument", "piano", "drum", "microphone",
                "tripod", "painting", "art", "film", "violin", "ukulele", "photography", "brush"));
        KEYWORDS.put("Event & Outdoors", words(
                "tent", "camping", "bicycle", "ball", "sports", "umbrella", "chair", "table", "lamp",
                "flag", "balloon", "hiking", "backpack", "racket", "cooler", "lantern", "sleeping bag"));

        USE_CASE.put("Formal & Attire", "Ideal for presentations, vivas, interviews and formal dinners.");
        USE_CASE.put("Academic & Stationery", "Useful for exams, assignments and lab classes.");
        USE_CASE.put("Tech & Gadgets", "Handy for presentations, coding sessions and group projects.");
        USE_CASE.put("Media & Creative", "Great for event coverage, club projects and creative assignments.");
        USE_CASE.put("Event & Outdoors", "Perfect for SUKMUM, camping trips and club events.");
    }

    private static Set<String> words(String... list) {
        return new HashSet<>(Arrays.asList(list));
    }

    // Only labels ML Kit is at least 50% sure about
    private final ImageLabeler labeler = ImageLabeling.getClient(
            new ImageLabelerOptions.Builder().setConfidenceThreshold(0.5f).build());

    /** Runs the on-device model on the photo. */
    public Task<Result> classify(Bitmap photo) {
        final long start = SystemClock.elapsedRealtime();
        InputImage image = InputImage.fromBitmap(PhotoUtils.scaleDown(photo), 0);

        return labeler.process(image).continueWith(task -> {
            List<ImageLabel> labels = task.getResult();   // throws if ML Kit failed
            long elapsed = SystemClock.elapsedRealtime() - start;
            Result result = buildResult(labels, elapsed);
            Log.d("NFR1_PERF", "AI classification in " + elapsed + "ms -> " + result.category
                    + " (" + Math.round(result.confidence * 100) + "%), labels=" + result.labels);
            return result;
        });
    }

    /** Turns ML Kit labels into a category suggestion + draft title/description. */
    static Result buildResult(List<ImageLabel> labels, long elapsedMs) {
        Map<String, Float> score = new HashMap<>();
        Map<String, Float> bestConfidence = new HashMap<>();
        Map<String, String> bestLabel = new HashMap<>();
        List<String> names = new ArrayList<>();

        for (ImageLabel label : labels) {
            String text = label.getText();
            float confidence = label.getConfidence();
            names.add(text);

            String lower = text.toLowerCase(Locale.ROOT);
            Set<String> labelWords = new HashSet<>(Arrays.asList(lower.split("[^a-z]+")));

            for (Map.Entry<String, Set<String>> entry : KEYWORDS.entrySet()) {
                if (matches(lower, labelWords, entry.getValue())) {
                    String category = entry.getKey();
                    score.merge(category, confidence, Float::sum);
                    if (confidence > bestConfidence.getOrDefault(category, 0f)) {
                        bestConfidence.put(category, confidence);
                        bestLabel.put(category, text);
                    }
                    break; // a label counts towards one category only
                }
            }
        }

        // Highest total score wins
        String category = null;
        float top = 0f;
        for (Map.Entry<String, Float> entry : score.entrySet()) {
            if (entry.getValue() > top) {
                top = entry.getValue();
                category = entry.getKey();
            }
        }

        String detected = names.isEmpty() ? "nothing specific"
                : String.join(", ", names.subList(0, Math.min(4, names.size()))).toLowerCase(Locale.ROOT);

        if (category == null) {
            String title = names.isEmpty() ? "" : names.get(0);
            return new Result(null, 0f, names, title,
                    "AI draft - detected: " + detected + ". Please describe the item and its condition.",
                    elapsedMs);
        }

        String title = bestLabel.get(category);
        String description = "AI draft - detected: " + detected + ". " + USE_CASE.get(category)
                + " Condition: please describe any marks, wear or missing parts.";
        return new Result(category, bestConfidence.get(category), names, title, description, elapsedMs);
    }

    // Multi-word keywords ("mobile phone") match as a phrase, single words must match a whole word
    private static boolean matches(String lowerLabel, Set<String> labelWords, Set<String> keywords) {
        for (String keyword : keywords) {
            if (keyword.contains(" ") ? lowerLabel.contains(keyword) : labelWords.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}