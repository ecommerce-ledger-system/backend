package com.ledger.api.order.domain;

import com.ledger.api.common.exception.InvalidInputException;

import java.util.Arrays;
import java.util.stream.Collectors;

/** 바깥에서 들어온 문자열을 enum 으로 바꾼다. 웹 계층이 도메인 enum 을 모르므로 변환은 도메인이 한다. */
final class Enums {

    private Enums() {
    }

    static <E extends Enum<E>> E parse(Class<E> type, String name, String field) {
        if (name == null || name.isBlank()) {
            throw new InvalidInputException(field + "는 필수입니다.");
        }
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            String allowed = Arrays.stream(type.getEnumConstants()).map(Enum::name).collect(Collectors.joining(", "));
            throw new InvalidInputException(field + " 값이 올바르지 않습니다: " + name + " (허용: " + allowed + ")");
        }
    }
}
