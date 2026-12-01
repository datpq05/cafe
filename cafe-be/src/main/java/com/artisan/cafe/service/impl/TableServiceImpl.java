package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.ReservationStatus;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CreateReservationRequest;
import com.artisan.cafe.dto.request.UpdateReservationRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ReservationResponse;
import com.artisan.cafe.dto.response.TableStatusResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.TableMapper;
import com.artisan.cafe.model.CafeTable;
import com.artisan.cafe.model.TableReservation;
import com.artisan.cafe.repository.CafeTableRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.TableReservationRepository;
import com.artisan.cafe.repository.TableStatusReader;
import com.artisan.cafe.service.TableService;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TableServiceImpl implements TableService {

    static final String TABLES_TOPIC = "/topic/staff/tables";
    private static final ZoneId SHOP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_PAGE_SIZE = 100;
    private static final Map<ReservationStatus, Set<ReservationStatus>> NEXT = Map.of(
            ReservationStatus.BOOKED, Set.of(ReservationStatus.SEATED, ReservationStatus.NO_SHOW,
                    ReservationStatus.CANCELLED));

    private final TableStatusReader statuses;
    private final CafeTableRepository tables;
    private final OrderRepository orders;
    private final TableReservationRepository reservations;
    private final TableMapper mapper;
    private final AfterCommitPublisher publisher;

    @Override
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public List<TableStatusResponse> list() {
        Map<Long, List<TableStatusReader.OpenOrderRow>> open = statuses.openOrders(null).stream()
                .collect(Collectors.groupingBy(TableStatusReader.OpenOrderRow::getTableId));
        return statuses.findAll().stream().map(row -> {
            TableStatusResponse response = mapper.toStatus(row);
            response.setOrders(mapper.toOrders(open.getOrDefault(row.getId(), List.of())));
            return response;
        }).toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public TableStatusResponse clean(long tableId) {
        CafeTable table = tables.findForUpdate(tableId).orElseThrow(TableServiceImpl::tableNotFound);
        if (!table.isActive()) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn đã ngừng sử dụng");
        }
        if (orders.countByTableIdAndStatusNotIn(tableId, List.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED)) > 0) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn còn đơn chưa kết thúc");
        }
        if (tables.markClean(tableId) > 0 && table.isDirty()) {
            publisher.publish(TABLES_TOPIC, tableId, "AVAILABLE");
        }
        return one(tableId);
    }

    @Override
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public PageResponse<ReservationResponse> reservations(LocalDate date, ReservationStatus status, Long tableId,
                                                          int page, int size) {
        Specification<TableReservation> filter = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (date != null) {
                all.add(cb.greaterThanOrEqualTo(root.<OffsetDateTime>get("startsAt"),
                        date.atStartOfDay(SHOP_ZONE).toOffsetDateTime()));
                all.add(cb.lessThan(root.<OffsetDateTime>get("startsAt"),
                        date.plusDays(1).atStartOfDay(SHOP_ZONE).toOffsetDateTime()));
            }
            if (status != null) {
                all.add(cb.equal(root.get("status"), status));
            }
            if (tableId != null) {
                all.add(cb.equal(root.get("table").get("id"), tableId));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
        Page<TableReservation> found = reservations.findAll(filter, PageRequest.of(Math.max(page, 0),
                Math.clamp(size, 1, MAX_PAGE_SIZE), Sort.by(Sort.Order.asc("startsAt"), Sort.Order.asc("id"))));
        return new PageResponse<>(found, mapper.toReservations(found.getContent()));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public ReservationResponse reserve(CreateReservationRequest request) {
        requireRange(request.getStartsAt(), request.getEndsAt());
        CafeTable table = lockActiveTable(request.getTableId());
        requireFree(table.getId(), request.getStartsAt(), request.getEndsAt(), 0);

        TableReservation reservation = new TableReservation();
        reservation.setTable(table);
        reservation.setCustomerId(request.getCustomerId());
        reservation.setGuestName(request.getGuestName().trim());
        reservation.setGuestPhone(OrderItemAssembler.blankToNull(request.getGuestPhone()));
        reservation.setGuests(request.getGuests());
        reservation.setStartsAt(request.getStartsAt());
        reservation.setEndsAt(request.getEndsAt());
        reservation.setCreatedBy(CurrentUser.employeeId().orElse(null));
        reservations.saveAndFlush(reservation);
        publisher.publish(TABLES_TOPIC, table.getId(), "RESERVATION_CHANGED");
        return mapper.toReservation(reservations.findWithTableById(reservation.getId()).orElseThrow());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public ReservationResponse updateReservation(long id, UpdateReservationRequest request) {
        boolean fields = request.getTableId() != null || request.getGuestName() != null
                || request.getGuestPhone() != null || request.getGuests() != null || request.getStartsAt() != null
                || request.getEndsAt() != null;
        if (!fields && request.getStatus() == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chưa có thay đổi nào");
        }
        TableReservation reservation = reservations.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy lịch đặt bàn"));
        Long oldTable = reservation.getTable().getId();
        if (reservation.getStatus() != ReservationStatus.BOOKED) {
            throw new AppException(ErrorCode.ORDER_INVALID_TRANSITION,
                    "Lịch đặt bàn " + reservation.getStatus() + " không còn thay đổi được");
        }
        if (fields) {
            applyFields(reservation, request);
        }
        ReservationStatus target = request.getStatus();
        if (target != null && target != ReservationStatus.BOOKED) {
            if (!NEXT.getOrDefault(reservation.getStatus(), Set.of()).contains(target)) {
                throw new AppException(ErrorCode.ORDER_INVALID_TRANSITION, reservation.getStatus() + " -> " + target);
            }
            reservation.setStatus(target);
        }
        reservations.saveAndFlush(reservation);
        publisher.publish(TABLES_TOPIC, reservation.getTable().getId(), "RESERVATION_CHANGED");
        if (!oldTable.equals(reservation.getTable().getId())) {
            publisher.publish(TABLES_TOPIC, oldTable, "RESERVATION_CHANGED");
        }
        return mapper.toReservation(reservations.findWithTableById(id).orElseThrow());
    }

    /** Kiểm tra trùng giờ trước khi gán, vì truy vấn sẽ tự đẩy thay đổi chưa kiểm xuống database. */
    private void applyFields(TableReservation reservation, UpdateReservationRequest request) {
        CafeTable table = reservation.getTable();
        if (request.getTableId() != null && !request.getTableId().equals(table.getId())) {
            table = lockActiveTable(request.getTableId());
        } else {
            tables.findForUpdate(table.getId());
        }
        OffsetDateTime start = request.getStartsAt() != null ? request.getStartsAt() : reservation.getStartsAt();
        OffsetDateTime end = request.getEndsAt() != null ? request.getEndsAt() : reservation.getEndsAt();
        if (request.getGuestName() != null && request.getGuestName().isBlank()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Nhập tên khách");
        }
        requireRange(start, end);
        requireFree(table.getId(), start, end, reservation.getId());

        reservation.setTable(table);
        reservation.setStartsAt(start);
        reservation.setEndsAt(end);
        if (request.getGuestName() != null) {
            reservation.setGuestName(request.getGuestName().trim());
        }
        if (request.getGuestPhone() != null) {
            reservation.setGuestPhone(OrderItemAssembler.blankToNull(request.getGuestPhone()));
        }
        if (request.getGuests() != null) {
            reservation.setGuests(request.getGuests());
        }
    }

    private CafeTable lockActiveTable(long tableId) {
        CafeTable table = tables.findForUpdate(tableId).orElseThrow(TableServiceImpl::tableNotFound);
        if (!table.isActive()) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn đã ngừng sử dụng");
        }
        return table;
    }

    private void requireFree(long tableId, OffsetDateTime start, OffsetDateTime end, long excludeId) {
        if (reservations.overlaps(tableId, start, end, excludeId)) {
            throw new AppException(ErrorCode.TABLE_UNAVAILABLE, "Bàn đã được đặt trong khung giờ này");
        }
    }

    private static void requireRange(OffsetDateTime start, OffsetDateTime end) {
        if (!end.isAfter(start)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Giờ kết thúc phải sau giờ bắt đầu");
        }
    }

    private TableStatusResponse one(long tableId) {
        TableStatusResponse response = mapper.toStatus(statuses.findById(tableId)
                .orElseThrow(TableServiceImpl::tableNotFound));
        response.setOrders(mapper.toOrders(statuses.openOrders(tableId)));
        return response;
    }

    private static NotFoundException tableNotFound() {
        return new NotFoundException("Không tìm thấy bàn");
    }
}
