package com.nttdata.eats.deliveryselection.selection.entity;

import java.io.Serializable;
import java.util.Objects;

/**
 * delivery_candidates の複合キー。
 */
public class DeliveryCandidateId implements Serializable {

    private String selectionRequestId;
    private Integer rank;

    public DeliveryCandidateId() {
    }

    public DeliveryCandidateId(String selectionRequestId, Integer rank) {
        this.selectionRequestId = selectionRequestId;
        this.rank = rank;
    }

    public String getSelectionRequestId() {
        return selectionRequestId;
    }

    public void setSelectionRequestId(String selectionRequestId) {
        this.selectionRequestId = selectionRequestId;
    }

    public Integer getRank() {
        return rank;
    }

    public void setRank(Integer rank) {
        this.rank = rank;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DeliveryCandidateId that)) {
            return false;
        }
        return Objects.equals(selectionRequestId, that.selectionRequestId)
                && Objects.equals(rank, that.rank);
    }

    @Override
    public int hashCode() {
        return Objects.hash(selectionRequestId, rank);
    }
}