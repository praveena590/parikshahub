package com.parikshahub.scoringresultsservice.answerkey;

/** One row of a submitted answer key (request body item for POST /api/answer-keys/{version}). */
public class AnswerKeyEntry {

    private String questionId;
    private String correctOption;
    private boolean dropped;
    private boolean multiCorrect;
    private String acceptedOptions;

    public String getQuestionId() {
        return questionId;
    }

    public void setQuestionId(String questionId) {
        this.questionId = questionId;
    }

    public String getCorrectOption() {
        return correctOption;
    }

    public void setCorrectOption(String correctOption) {
        this.correctOption = correctOption;
    }

    public boolean isDropped() {
        return dropped;
    }

    public void setDropped(boolean dropped) {
        this.dropped = dropped;
    }

    public boolean isMultiCorrect() {
        return multiCorrect;
    }

    public void setMultiCorrect(boolean multiCorrect) {
        this.multiCorrect = multiCorrect;
    }

    public String getAcceptedOptions() {
        return acceptedOptions;
    }

    public void setAcceptedOptions(String acceptedOptions) {
        this.acceptedOptions = acceptedOptions;
    }
}
