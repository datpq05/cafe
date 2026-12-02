package com.artisan.cafe;

import com.artisan.cafe.common.enums.SwapRequestStatus;
import com.artisan.cafe.dto.response.SwapRequestResponse;
import com.artisan.cafe.mapper.SwapRequestMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;

import static org.assertj.core.api.Assertions.assertThat;

class MySwapRequestMapperTests {

    private final SwapRequestMapper mapper = Mappers.getMapper(SwapRequestMapper.class);

    @ParameterizedTest
    @EnumSource(SwapRequestStatus.class)
    void coThaoTacTheoDungNguoiVaMoiTrangThai(SwapRequestStatus status) {
        SwapRequestResponse source = new SwapRequestResponse();
        source.setId(7L);
        source.setRequestedBy(1000L);
        source.setSwapWith(2000L);
        source.setStatus(status.name());
        boolean requested = status == SwapRequestStatus.REQUESTED;
        boolean open = requested || status == SwapRequestStatus.ACCEPTED;

        var sender = mapper.toMyResponse(source, 1000L);
        assertThat(sender.getId()).isEqualTo(7L);
        assertThat(sender.isCanAccept()).isFalse();
        assertThat(sender.isCanDecline()).isFalse();
        assertThat(sender.isCanCancel()).isEqualTo(open);

        var recipient = mapper.toMyResponse(source, 2000L);
        assertThat(recipient.isCanAccept()).isEqualTo(requested);
        assertThat(recipient.isCanDecline()).isEqualTo(open);
        assertThat(recipient.isCanCancel()).isFalse();

        var outsider = mapper.toMyResponse(source, 3000L);
        assertThat(outsider.isCanAccept()).isFalse();
        assertThat(outsider.isCanDecline()).isFalse();
        assertThat(outsider.isCanCancel()).isFalse();
    }
}
