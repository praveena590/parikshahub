package com.parikshahub.scoringresultsservice.answerkey;

/** Plain data holder for one row in scoring.answer_keys. */
public class AnswerKey {

    private Long id;
    private String questionId;
    private String version;
    private String correctOption;
    private boolean dropped;
    private boolean multiCorrect;
    private String acceptedOptions;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getQuestionId() {
        return questionId;
    }

    public void setQuestionId(String questionId) {
        this.questionId = questionId;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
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
