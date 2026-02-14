package com.caregiver.scheduleservice.service;

import com.caregiver.scheduleservice.dto.ShiftRequest;
import com.caregiver.scheduleservice.dto.ShiftResponse;
import com.caregiver.scheduleservice.model.Shift;
import com.caregiver.scheduleservice.repository.ShiftRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShiftService {

    private final ShiftRepository shiftRepository;

    //manager's deal with shifts
    //manager can create a shift and assign a caregiver to it
    public void createShift(ShiftRequest shiftRequest) {
        Shift shift = Shift.builder()
                .userId(shiftRequest.getUserId())
                .date(shiftRequest.getDate())
                .start(shiftRequest.getStart())
                .end(shiftRequest.getEnd())
                .build();
        shiftRepository.save(shift);
        log.info("Shift {} was saved", shift.getId());
    }

    public List<ShiftResponse> getAllShifts() {
        List<Shift> shifts = shiftRepository.findAll();
        return shifts.stream().map(this::mapToShiftResponse).toList();
    }

    private ShiftResponse mapToShiftResponse(Shift shift) {
        return ShiftResponse.builder()
                .id(shift.getId())
                .userId(shift.getUserId())
                .date(shift.getDate())
                .start(shift.getStart())
                .end(shift.getEnd())
                .build();
    }

}
