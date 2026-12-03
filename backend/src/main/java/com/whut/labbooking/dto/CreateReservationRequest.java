package com.whut.labbooking.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class CreateReservationRequest {
    private Long deviceId;
    private LocalDate bookDate;
    /** 30 分钟块序号，0 起 */
    private List<Integer> blocks;
    private String purpose;
    private Integer attendees;
}
