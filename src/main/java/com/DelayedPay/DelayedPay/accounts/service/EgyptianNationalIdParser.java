package com.DelayedPay.DelayedPay.accounts.service;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Period;
import java.util.Objects;
import java.util.regex.Pattern;

public final class EgyptianNationalIdParser {

  public static final int MINIMUM_REGISTRATION_AGE = 16;
  private static final Pattern FOURTEEN_DIGITS = Pattern.compile("^[0-9]{14}$");

  private EgyptianNationalIdParser() {}

  public static LocalDate extractBirthDate(String nationalId) {
    if (nationalId == null || !FOURTEEN_DIGITS.matcher(nationalId).matches()) {
      throw new IllegalArgumentException("Egyptian National ID must be exactly 14 numeric digits");
    }

    char centuryDigit = nationalId.charAt(0);
    int centuryBase =
        switch (centuryDigit) {
          case '2' -> 1900;
          case '3' -> 2000;
          default ->
              throw new IllegalArgumentException(
                  "Invalid century digit in Egyptian National ID: " + centuryDigit);
        };

    int year = centuryBase + Integer.parseInt(nationalId.substring(1, 3));
    int month = Integer.parseInt(nationalId.substring(3, 5));
    int day = Integer.parseInt(nationalId.substring(5, 7));

    try {
      return LocalDate.of(year, month, day);
    } catch (DateTimeException e) {
      throw new IllegalArgumentException(
          "Invalid birth date encoded in Egyptian National ID: " + nationalId, e);
    }
  }

  public static boolean isAtLeastMinimumAge(
      String nationalId, LocalDate registrationDate, int minimumAge) {
    Objects.requireNonNull(registrationDate, "registrationDate must not be null");
    LocalDate birthDate = extractBirthDate(nationalId);
    if (birthDate.isAfter(registrationDate)) {
      return false;
    }
    return Period.between(birthDate, registrationDate).getYears() >= minimumAge;
  }

  public static LocalDate extractAndVerifyMinimumAge(
      String nationalId, LocalDate registrationDate) {
    Objects.requireNonNull(registrationDate, "registrationDate must not be null");
    LocalDate birthDate = extractBirthDate(nationalId);
    if (birthDate.isAfter(registrationDate)) {
      throw new IllegalArgumentException("Birth date in National ID cannot be in the future");
    }
    int age = Period.between(birthDate, registrationDate).getYears();
    if (age < MINIMUM_REGISTRATION_AGE) {
      throw new IllegalArgumentException(
          "Customer must be at least "
              + MINIMUM_REGISTRATION_AGE
              + " years old to register, got age: "
              + age);
    }
    return birthDate;
  }
}
