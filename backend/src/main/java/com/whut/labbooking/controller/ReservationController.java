package com.whut.labbooking.controller;

import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.dto.CancelRequest;
import com.whut.labbooking.dto.CreateReservationRequest;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @PostMapping
    public Result<Reservation> create(@RequestBody CreateReservationRequest req) {
        return Result.ok(reservationService.create(req, UserContext.get()));
    }

    @GetMapping("/mine")
    public Result<PageResult<Reservation>> mine(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "10") int size,
                                                @RequestParam(required = false) String status) {
        return Result.ok(reservationService.pageMine(UserContext.get().getId(), status, page, size));
    }

    @GetMapping("/{id}")
    public Result<Reservation> detail(@PathVariable Long id) {
        return Result.ok(reservationService.detail(id, UserContext.get()));
    }

    @GetMapping("/{id}/timeline")
    public Result<java.util.List<java.util.Map<String, Object>>> timeline(@PathVariable Long id) {
        return Result.ok(reservationService.timeline(id, UserContext.get()));
    }

    @PostMapping("/{id}/cancel")
    public Result<Reservation> cancel(@PathVariable Long id, @RequestBody(required = false) CancelRequest req) {
        return Result.ok(reservationService.cancel(id, req == null ? null : req.getReason(), UserContext.get()));
    }

    @PostMapping("/{id}/checkin")
    public Result<Reservation> checkIn(@PathVariable Long id) {
        return Result.ok(reservationService.checkIn(id, UserContext.get()));
    }

    @PostMapping("/{id}/complete")
    public Result<Reservation> complete(@PathVariable Long id) {
        return Result.ok(reservationService.complete(id, UserContext.get()));
    }
}
