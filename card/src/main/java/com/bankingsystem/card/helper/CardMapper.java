package com.bankingsystem.card.helper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import com.bankingsystem.card.dto.CardDto;
import com.bankingsystem.card.entity.Card;

import org.mapstruct.factory.Mappers;
@Mapper(componentModel = "spring")
public interface CardMapper {

    CardMapper INSTANCE = Mappers.getMapper(CardMapper.class);

    CardDto toCardDto(Card card);

    Card toCard(CardDto cardResponse);

    List<CardDto> toCardDtoList(List<Card> cards);
}

