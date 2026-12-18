import java.io.Console;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Standalone interactive demo client for the DelayedPay backend.
 *
 * <p>Run with: {@code java cli/DelayedPayCli.java}
 *
 * <p>This file intentionally lives outside src/main/java and src/test/java. It uses only the JDK so
 * it does not affect Spring Boot packaging, Spotless, or JaCoCo.
 */
public final class DelayedPayCli {

  private static final String DEFAULT_BASE_URL = "http://localhost:8080";
  private static final String WEBHOOK_SECRET_HEADER = "X-TopUpNet-Webhook-Secret";
  private static final String DEFAULT_WEBHOOK_SECRET_HINT = "dev-topupnet-webhook-secret";
  private static final String SEED_POS_TERMINAL_ACCOUNT_ID = "33333333-3333-3333-3333-333333333301";

  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

  private static final Pattern ELEVEN_DIGITS = Pattern.compile("\\d{11}");
  private static final Pattern FOURTEEN_DIGITS = Pattern.compile("\\d{14}");
  private static final Pattern SIXTEEN_DIGITS = Pattern.compile("\\d{16}");
  private static final Pattern THREE_DIGITS = Pattern.compile("\\d{3}");
  private static final Pattern EXPIRY_MONTH_YEAR = Pattern.compile("^(0[1-9]|1[0-2])/[0-9]{2}$");
  private static final Pattern FEE_TYPE = Pattern.compile("FIXED|PERCENTAGE|TIERED");

  private final Scanner scanner;
  private final HttpClient httpClient;

  private String baseUrl;

  private String token;
  private String tokenType = "Bearer";
  private long expiresInSeconds;
  private long tokenExpiresAtEpochSeconds;
  private String userId;
  private String identifier;
  private String role;
  private String accountId;

  private String lastPaymentReference;
  private String lastIdempotencyKey;
  private String lastKycRequestId;
  private String lastRegisteredUserId;
  private String lastRegisteredMobile;

  private String lastCallbackReference;
  private String lastCallbackStatus;
  private String lastCallbackProviderTxId;
  private String lastCallbackReason;
  private String webhookSecret;

  private DelayedPayCli(String baseUrl) {
    this.baseUrl = baseUrl;
    this.scanner = new Scanner(System.in, StandardCharsets.UTF_8);
    this.httpClient =
        HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
  }

  public static void main(String[] args) {
    String resolvedBaseUrl;
    try {
      resolvedBaseUrl = resolveBaseUrl(args);
    } catch (IllegalArgumentException ex) {
      System.out.println("Error: " + ex.getMessage());
      printUsage();
      return;
    }
    if (resolvedBaseUrl == null) {
      return;
    }
    new DelayedPayCli(resolvedBaseUrl).run();
  }

  private static String resolveBaseUrl(String[] args) {
    String cliValue = null;
    for (int i = 0; i < args.length; i++) {
      String arg = args[i];
      if (arg.equals("--help") || arg.equals("-h")) {
        printUsage();
        return null;
      }
      if (arg.startsWith("--base-url=")) {
        cliValue = arg.substring("--base-url=".length());
      } else if (arg.equals("--base-url")) {
        if (i + 1 >= args.length) {
          throw new IllegalArgumentException("--base-url requires a value.");
        }
        cliValue = args[++i];
      } else {
        throw new IllegalArgumentException("Unknown argument: " + arg);
      }
    }

    String envValue = System.getenv("PAYLINK_BASE_URL");
    String chosen =
        cliValue != null
            ? cliValue
            : (envValue != null && !envValue.isBlank() ? envValue : DEFAULT_BASE_URL);
    return normalizeBaseUrl(chosen);
  }

  private static String normalizeBaseUrl(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Base URL must not be blank.");
    }
    String trimmed = value.trim();
    while (trimmed.endsWith("/")) {
      trimmed = trimmed.substring(0, trimmed.length() - 1);
    }
    URI uri;
    try {
      uri = URI.create(trimmed);
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException("Invalid base URL: " + value);
    }
    String scheme = uri.getScheme();
    if (scheme == null
        || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
      throw new IllegalArgumentException("Base URL must start with http:// or https://.");
    }
    if (uri.getHost() == null || uri.getHost().isBlank()) {
      throw new IllegalArgumentException("Base URL must include a host.");
    }
    String path = uri.getRawPath();
    if (path != null && !path.isEmpty() && !path.equals("/")) {
      throw new IllegalArgumentException(
          "Base URL must not include a path; use scheme://host:port.");
    }
    if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
      throw new IllegalArgumentException("Base URL must not include a query or fragment.");
    }
    return trimmed;
  }

  private static void printUsage() {
    System.out.println(
        "Usage: java cli/DelayedPayCli.java [--base-url=http://localhost:8080] [--help]");
    System.out.println("Default base URL: " + DEFAULT_BASE_URL);
    System.out.println("Environment override: PAYLINK_BASE_URL (a CLI argument wins).");
  }

  private void run() {
    System.out.println("DelayedPay CLI demo client");
    System.out.println("Base URL: " + baseUrl);
    System.out.println("Type 0 in any submenu to go back.");
    System.out.println(
        "CLI session state is not saved locally, but mutating API calls persist to the backend.");
    while (true) {
      printMainMenu();
      String choice = readLine("Select> ");
      if (choice == null) {
        System.out.println("EOF received; exiting.");
        return;
      }
      switch (choice.trim()) {
        case "1":
          authMenu();
          break;
        case "2":
          customerWalletMenu();
          break;
        case "3":
          billersMenu();
          break;
        case "4":
          paymentsMenu();
          break;
        case "5":
          agentMenu();
          break;
        case "6":
          supportMenu();
          break;
        case "7":
          adminMenu();
          break;
        case "8":
          callbackMenu();
          break;
        case "9":
          configMenu();
          break;
        case "0":
          System.out.println("Goodbye.");
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option: " + choice.trim() + ". Enter 0-9.");
          break;
      }
    }
  }

  private void printMainMenu() {
    System.out.println();
    System.out.println("=== DelayedPay demo ===");
    System.out.println(
        "Session: "
            + (token == null ? "not logged in" : orNone(role) + " / " + orNone(identifier))
            + " | Base URL: "
            + baseUrl);
    System.out.println("1) Auth (Register, Login, Show current session, Logout / switch user)");
    System.out.println(
        "2) Customer & Wallet (Submit KYC, Balance, Transactions, Card Top-Up)");
    System.out.println(
        "3) Billers (List billers, Get biller details, Get biller required fields)");
    System.out.println(
        "4) Payments (Submit payment - CUSTOMER/AGENT, idempotency replay)");
    System.out.println("5) Agent (Agent cash top-up)");
    System.out.println("6) Support (Lookup payment by reference)");
    System.out.println("7) Admin (KYC, users, ledger, billers)");
    System.out.println(
        "8) Demo / Callback helper (TopUpNet success/failure/duplicate callback)");
    System.out.println("9) CLI settings (Change base URL / view active settings)");
    System.out.println("0) Exit");
  }

  private void printHeader(String title) {
    System.out.println();
    System.out.println("=== " + title + " ===");
  }

  private void authMenu() {
    while (true) {
      printHeader("Auth");
      System.out.println("1) Register customer");
      System.out.println("2) Login");
      System.out.println("3) Show current session");
      System.out.println("4) Logout / switch user");
      System.out.println("0) Back");
      String choice = readLine("Auth> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          register();
          break;
        case "2":
          login();
          break;
        case "3":
          showSession();
          break;
        case "4":
          logout();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-4.");
          break;
      }
    }
  }

  private void register() {
    printHeader("Register customer");
    String fullName = readRequired("Full name");
    if (fullName == null) {
      return;
    }
    String mobileNumber =
        readPattern(
            "Mobile number (11 digits)",
            ELEVEN_DIGITS,
            "Mobile number must be exactly 11 digits.",
            null);
    if (mobileNumber == null) {
      return;
    }
    String nationalId =
        readPattern(
            "National ID (14 digits)",
            FOURTEEN_DIGITS,
            "National ID must be exactly 14 digits.",
            null);
    if (nationalId == null) {
      return;
    }
    String password = readPassword("Password (at least 8 characters)");
    if (password == null) {
      return;
    }
    if (password.isBlank()) {
      System.out.println("Password must not be blank.");
      return;
    }
    if (password.length() < 8) {
      System.out.println("Password must be at least 8 characters.");
      return;
    }

    JsonBody body =
        new JsonBody()
            .put("fullName", fullName)
            .put("mobileNumber", mobileNumber)
            .put("nationalId", nationalId)
            .put("password", password);
    ApiResponse response =
        send("POST", "/api/v1/auth/register", body.build(), null, false, false);
    if (response != null && response.ok()) {
      Object json = parseJsonOrNull(response.body);
      lastRegisteredUserId = findString(json, "userId");
      lastRegisteredMobile = findString(json, "mobileNumber");
      System.out.println("Registration accepted (HTTP " + response.status + ").");
      System.out.println(
          "New user ID: "
              + orNone(lastRegisteredUserId)
              + ", mobile: "
              + orNone(lastRegisteredMobile));
      System.out.println("Use Auth > Login with the mobile number to obtain a JWT.");
    }
  }

  private void login() {
    printHeader("Login");
    System.out.println(
        "Seed hints: admin EMP-ADMIN-01 / AdminPass#2026, agent AGT-CAIRO-01 / AgentPass#2026.");
    System.out.println("Customers must register first, then log in with their mobile number.");
    String loginIdentifier =
        readRequired("Identifier (customer mobile / agent code / admin employee code)");
    if (loginIdentifier == null) {
      return;
    }
    String password = readPassword("Password");
    if (password == null) {
      return;
    }
    if (password.isBlank()) {
      System.out.println("Password must not be blank.");
      return;
    }

    JsonBody body = new JsonBody().put("identifier", loginIdentifier).put("password", password);
    ApiResponse response = send("POST", "/api/v1/auth/login", body.build(), null, false, false);
    if (response == null || !response.ok()) {
      System.out.println("Login failed.");
      return;
    }

    Object json = parseJsonOrNull(response.body);
    String accessToken = findString(json, "accessToken");
    if (accessToken == null || accessToken.isBlank()) {
      System.out.println("Login response did not contain accessToken.");
      return;
    }

    token = accessToken;
    tokenType = valueOrDefault(findString(json, "tokenType"), "Bearer");
    expiresInSeconds = parseLong(findString(json, "expiresInSeconds"), 0L);
    userId = findString(json, "userId");
    identifier = findString(json, "identifier");
    role = findString(json, "role");
    accountId = findString(json, "accountId");

    Map<String, String> claims = decodeJwtClaims(token);
    if (userId == null) {
      userId = claims.get("sub");
    }
    if (identifier == null) {
      identifier = claims.get("identifier");
    }
    if (identifier == null) {
      identifier = loginIdentifier;
    }
    if (role == null) {
      role = claims.get("role");
    }
    if (accountId == null) {
      accountId = claims.get("accountId");
    }

    long jwtExpiry = parseLong(claims.get("exp"), 0L);
    if (jwtExpiry > 0) {
      tokenExpiresAtEpochSeconds = jwtExpiry;
    } else if (expiresInSeconds > 0) {
      tokenExpiresAtEpochSeconds = Instant.now().getEpochSecond() + expiresInSeconds;
    } else {
      tokenExpiresAtEpochSeconds = 0;
    }

    System.out.println("Logged in as " + orNone(role) + " (" + orNone(identifier) + ").");
  }

  private void showSession() {
    printHeader("Current session");
    if (token == null) {
      System.out.println("Not logged in.");
    } else {
      System.out.println("Role:        " + orNone(role));
      System.out.println("User ID:     " + orNone(userId));
      System.out.println("Identifier:  " + orNone(identifier));
      System.out.println("Account ID:  " + orNone(accountId));
      System.out.println("Token type:  " + orNone(tokenType));
      System.out.println("JWT:         " + maskToken(token));
      System.out.println("Expires:     " + describeExpiry());
    }
    System.out.println("Last payment reference: " + orNone(lastPaymentReference));
    System.out.println("Last idempotency key:   " + orNone(lastIdempotencyKey));
    System.out.println("Last KYC request ID:    " + orNone(lastKycRequestId));
    System.out.println(
        "Last registered user:   "
            + orNone(lastRegisteredUserId)
            + (lastRegisteredMobile == null ? "" : " (" + lastRegisteredMobile + ")"));
    System.out.println("Last callback:          " + describeLastCallback());
  }

  private void logout() {
    boolean hadSession = token != null;
    token = null;
    tokenType = "Bearer";
    expiresInSeconds = 0;
    tokenExpiresAtEpochSeconds = 0;
    userId = null;
    identifier = null;
    role = null;
    accountId = null;
    if (hadSession) {
      System.out.println(
          "Logged out. Last payment/idempotency references were kept for the demo.");
    } else {
      System.out.println("No active session.");
    }
  }

  private String describeExpiry() {
    if (tokenExpiresAtEpochSeconds > 0) {
      return Instant.ofEpochSecond(tokenExpiresAtEpochSeconds).toString();
    }
    if (expiresInSeconds > 0) {
      return "in " + expiresInSeconds + " seconds";
    }
    return "<unknown>";
  }

  private String describeLastCallback() {
    if (lastCallbackReference == null) {
      return "<none>";
    }
    StringBuilder description = new StringBuilder();
    description.append(orNone(lastCallbackStatus)).append(" reference=").append(lastCallbackReference);
    if (lastCallbackProviderTxId != null) {
      description.append(" providerTxId=").append(lastCallbackProviderTxId);
    }
    if (lastCallbackReason != null) {
      description.append(" reason=").append(lastCallbackReason);
    }
    return description.toString();
  }

  private void customerWalletMenu() {
    while (true) {
      printHeader("Customer & Wallet");
      System.out.println("1) Submit KYC");
      System.out.println("2) Balance");
      System.out.println("3) Transactions");
      System.out.println("4) Card top-up");
      System.out.println("0) Back");
      String choice = readLine("Wallet> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          submitKyc();
          break;
        case "2":
          showBalance();
          break;
        case "3":
          showTransactions();
          break;
        case "4":
          cardTopUp();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-4.");
          break;
      }
    }
  }

  private void submitKyc() {
    if (!ensureRole("CUSTOMER")) {
      return;
    }
    printHeader("Submit KYC");
    String front = readMaxLength("nationalIdFrontRef (e.g. s3://kyc/front.jpg)", 512);
    if (front == null) {
      return;
    }
    String back = readMaxLength("nationalIdBackRef (e.g. s3://kyc/back.jpg)", 512);
    if (back == null) {
      return;
    }
    String selfie = readMaxLength("liveSelfieRef (e.g. s3://kyc/selfie.jpg)", 512);
    if (selfie == null) {
      return;
    }

    JsonBody body =
        new JsonBody()
            .put("nationalIdFrontRef", front)
            .put("nationalIdBackRef", back)
            .put("liveSelfieRef", selfie);
    ApiResponse response = send("POST", "/api/v1/kyc", body.build(), null, true);
    if (response != null && response.ok()) {
      Object json = parseJsonOrNull(response.body);
      lastKycRequestId = findString(json, "kycRequestId");
      System.out.println(
          "KYC request ID: "
              + orNone(lastKycRequestId)
              + " (status "
              + orNone(findString(json, "status"))
              + ")");
    }
  }

  private void showBalance() {
    if (!ensureRole("CUSTOMER")) {
      return;
    }
    send("GET", "/api/v1/wallets/me/balance", null, null, true);
  }

  private void showTransactions() {
    if (!ensureRole("CUSTOMER")) {
      return;
    }
    printHeader("Wallet transactions");

    String type =
        readOptional("Type (TOP_UP, BILL_PAYMENT, REFUND; blank for all)", "");
    if (type == null) {
      return;
    }
    String from =
        readOptional("From instant (ISO-8601, e.g. 2026-01-01T00:00:00Z; blank for none)", "");
    if (from == null) {
      return;
    }
    String to = readOptional("To instant (ISO-8601; blank for none)", "");
    if (to == null) {
      return;
    }
    Integer page = readInt("Page", 0, 0, Integer.MAX_VALUE);
    if (page == null) {
      return;
    }
    Integer size = readInt("Size", 20, 1, 100);
    if (size == null) {
      return;
    }

    if (!type.isBlank()) {
      type = type.toUpperCase(Locale.ROOT);
      if (!type.equals("TOP_UP") && !type.equals("BILL_PAYMENT") && !type.equals("REFUND")) {
        System.out.println("Type must be TOP_UP, BILL_PAYMENT, or REFUND.");
        return;
      }
    }
    if (!from.isBlank() && !isValidInstant(from)) {
      System.out.println("Invalid from instant: " + from);
      return;
    }
    if (!to.isBlank() && !isValidInstant(to)) {
      System.out.println("Invalid to instant: " + to);
      return;
    }

    StringBuilder path =
        new StringBuilder("/api/v1/wallets/me/transactions?page=")
            .append(page)
            .append("&size=")
            .append(size);
    if (!type.isBlank()) {
      path.append("&type=").append(encode(type));
    }
    if (!from.isBlank()) {
      path.append("&from=").append(encode(from));
    }
    if (!to.isBlank()) {
      path.append("&to=").append(encode(to));
    }
    send("GET", path.toString(), null, null, true);
  }

  private void cardTopUp() {
    if (!ensureRole("CUSTOMER")) {
      return;
    }
    printHeader("Card top-up");
    BigDecimal amount =
        readAmount(
            "Amount in EGP (min 5.00; BASIC max 5000.00; VERIFIED max 10000.00)",
            new BigDecimal("100.00"),
            new BigDecimal("5.00"));
    if (amount == null) {
      return;
    }
    String cardNumber =
        readPattern(
            "Card number (16 digits; ending 0000 is declined)",
            SIXTEEN_DIGITS,
            "Card number must be exactly 16 digits.",
            "4111111111111111");
    if (cardNumber == null) {
      return;
    }
    String expiry;
    while (true) {
      expiry =
          readPattern(
              "Expiry (MM/YY)",
              EXPIRY_MONTH_YEAR,
              "Expiry must be MM/YY.",
              "12/30");
      if (expiry == null) {
        return;
      }
      if (!isExpiredCardExpiry(expiry)) {
        break;
      }
      System.out.println("Card is expired: " + expiry + ". Enter a future expiry.");
    }
    String cvv =
        readPattern("CVV (3 digits)", THREE_DIGITS, "CVV must be exactly 3 digits.", "123");
    if (cvv == null) {
      return;
    }
    String idempotencyKey = promptIdempotencyKey();
    if (idempotencyKey == null) {
      return;
    }

    JsonBody body =
        new JsonBody()
            .put("idempotencyKey", idempotencyKey)
            .put("amount", amount)
            .put("cardNumber", cardNumber)
            .put("expiryMonthYear", expiry)
            .put("cvv", cvv);
    ApiResponse response = send("POST", "/api/v1/top-ups/card", body.build(), null, true, false);
    printReplayHint(response);
  }

  private void billersMenu() {
    while (true) {
      printHeader("Billers");
      System.out.println("1) List billers");
      System.out.println("2) Get biller details");
      System.out.println("3) Get biller required fields");
      System.out.println("0) Back");
      String choice = readLine("Billers> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          listBillers();
          break;
        case "2":
          getBillerDetails();
          break;
        case "3":
          getBillerFields();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-3.");
          break;
      }
    }
  }

  private void listBillers() {
    if (!ensureAuth()) {
      return;
    }
    send("GET", "/api/billers", null, null, true);
  }

  private void adminListBillers() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    send("GET", "/api/admin/billers", null, null, true);
  }

  private void getBillerDetails() {
    if (!ensureAuth()) {
      return;
    }
    String code = readRequired("Biller code (e.g. ELECTROCO)");
    if (code == null) {
      return;
    }
    send(
        "GET",
        "/api/billers/" + encode(code.trim().toUpperCase(Locale.ROOT)),
        null,
        null,
        true);
  }

  private void getBillerFields() {
    if (!ensureAuth()) {
      return;
    }
    String code = readRequired("Biller code (e.g. ELECTROCO)");
    if (code == null) {
      return;
    }
    send(
        "GET",
        "/api/billers/" + encode(code.trim().toUpperCase(Locale.ROOT)) + "/fields",
        null,
        null,
        true);
  }

  private void paymentsMenu() {
    while (true) {
      printHeader("Payments");
      System.out.println(
          "Backend contract: idempotency is the JSON field `idempotencyKey` (no Idempotency-Key header).");
      System.out.println("1) Submit payment (CUSTOMER flow)");
      System.out.println("2) Submit payment (AGENT flow; prompts for customerPhone)");
      System.out.println("3) Bill inquiry (fee preview before payment)");
      System.out.println("0) Back");
      String choice = readLine("Payments> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          submitPayment(false);
          break;
        case "2":
          submitPayment(true);
          break;
        case "3":
          billInquiry();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-3.");
          break;
      }
    }
  }

  private void submitPayment(boolean agentFlow) {
    if (!ensureAuth()) {
      return;
    }
    if (agentFlow && role != null && !role.equalsIgnoreCase("AGENT")) {
      System.out.println(
          "Note: current role is "
              + role
              + ", but the AGENT flow expects AGENT. Sending anyway so the server response is visible.");
    }
    if (!agentFlow && role != null && !role.equalsIgnoreCase("CUSTOMER")) {
      System.out.println(
          "Note: current role is "
              + role
              + ", but the CUSTOMER flow expects CUSTOMER. Sending anyway so the server response is visible.");
    }

    printHeader(agentFlow ? "Submit payment (AGENT flow)" : "Submit payment (CUSTOMER flow)");
    String billerCode = readRequired("Biller code (e.g. TOPUPNET, ELECTROCO, AQUACO, NETCO)");
    if (billerCode == null) {
      return;
    }
    String billRef = readMaxLength("Bill reference (max 100 chars)", 100);
    if (billRef == null) {
      return;
    }
    BigDecimal amount = readAmount("Amount in EGP", new BigDecimal("10.00"));
    if (amount == null) {
      return;
    }

    String customerPhone = null;
    if (agentFlow) {
      customerPhone =
          readPattern(
              "Customer mobile (11 digits)",
              ELEVEN_DIGITS,
              "Customer mobile must be exactly 11 digits.",
              lastRegisteredMobile);
      if (customerPhone == null) {
        return;
      }
    }

    String idempotencyKey = promptIdempotencyKey();
    if (idempotencyKey == null) {
      return;
    }

    JsonBody body =
        new JsonBody()
            .put("billerCode", billerCode.trim().toUpperCase(Locale.ROOT))
            .put("billRef", billRef)
            .put("amount", amount)
            .put("idempotencyKey", idempotencyKey);
    if (agentFlow) {
      body.put("customerPhone", customerPhone);
    }

    ApiResponse response = send("POST", "/api/v1/payments", body.build(), null, true);
    if (response != null && response.ok()) {
      Object json = parseJsonOrNull(response.body);
      String paymentReference = findString(json, "paymentReference");
      if (paymentReference != null) {
        lastPaymentReference = paymentReference;
      }
      System.out.println(
          "Payment reference: "
              + orNone(paymentReference)
              + ", state: "
              + orNone(findString(json, "state"))
              + ", idempotentReplay: "
              + orNone(findString(json, "idempotentReplay")));
      printReplayHint(response);
    }
  }

  private void billInquiry() {
    if (!ensureAuth()) {
      return;
    }
    if (role != null && !role.equalsIgnoreCase("CUSTOMER") && !role.equalsIgnoreCase("AGENT")) {
      System.out.println(
          "Note: current role is "
              + role
              + ", but bill inquiry expects CUSTOMER or AGENT. Sending anyway so the server response is visible.");
    }
    printHeader("Bill inquiry");
    String billerCode = readRequired("Biller code (e.g. ELECTROCO)");
    if (billerCode == null) {
      return;
    }
    String billRef = readMaxLength("Bill reference (max 100 chars)", 100);
    if (billRef == null) {
      return;
    }
    String amountInput = readOptional("Amount in EGP (optional; only for top-up billers)", "");
    if (amountInput == null) {
      return;
    }
    JsonBody body =
        new JsonBody()
            .put("billerCode", billerCode.trim().toUpperCase(Locale.ROOT))
            .put("billRef", billRef);
    if (!amountInput.isBlank()) {
      BigDecimal amount;
      try {
        amount = new BigDecimal(amountInput);
      } catch (NumberFormatException ex) {
        System.out.println("Invalid amount: " + amountInput);
        return;
      }
      if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
        System.out.println("Amount must be positive with at most 2 decimal places.");
        return;
      }
      body.put("amount", amount);
    }
    send("POST", "/api/v1/bill-inquiries", body.build(), null, true);
  }

  private void agentMenu() {
    while (true) {
      printHeader("Agent");
      System.out.println("1) Agent cash top-up");
      System.out.println("0) Back");
      String choice = readLine("Agent> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          agentCashTopUp();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-1.");
          break;
      }
    }
  }

  private void agentCashTopUp() {
    if (!ensureRole("AGENT")) {
      return;
    }
    printHeader("Agent cash top-up");
    String posTerminalAccountId =
        readUuid("POS terminal account ID (seed default)", SEED_POS_TERMINAL_ACCOUNT_ID);
    if (posTerminalAccountId == null) {
      return;
    }
    String customerMobileNumber =
        readPattern(
            "Customer mobile (11 digits)",
            ELEVEN_DIGITS,
            "Customer mobile must be exactly 11 digits.",
            lastRegisteredMobile);
    if (customerMobileNumber == null) {
      return;
    }
    BigDecimal amount =
        readAmount("Amount in EGP (min 5.00)", new BigDecimal("100.00"), new BigDecimal("5.00"));
    if (amount == null) {
      return;
    }
    String idempotencyKey = promptIdempotencyKey();
    if (idempotencyKey == null) {
      return;
    }

    JsonBody body =
        new JsonBody()
            .put("posTerminalAccountId", posTerminalAccountId)
            .put("customerMobileNumber", customerMobileNumber)
            .put("idempotencyKey", idempotencyKey)
            .put("amount", amount);
    ApiResponse response = send("POST", "/api/v1/top-ups/agent-cash", body.build(), null, true);
    printReplayHint(response);
  }

  private void supportMenu() {
    while (true) {
      printHeader("Support");
      System.out.println(
          "Note: V3 seeds no SUPPORT user, so lookup returns 403 unless one exists.");
      System.out.println("1) Lookup payment by reference (defaults to last paymentReference)");
      System.out.println("0) Back");
      String choice = readLine("Support> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          lookupPayment();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-1.");
          break;
      }
    }
  }

  private void lookupPayment() {
    if (!ensureRole("SUPPORT")) {
      return;
    }
    String reference = readOptional("Payment reference (e.g. PAY-1234-5678)", lastPaymentReference);
    if (reference == null || reference.isBlank()) {
      System.out.println("Payment reference is required.");
      return;
    }
    send(
        "GET",
        "/api/v1/support/payments/" + encode(reference.trim()),
        null,
        null,
        true);
  }

  private void adminMenu() {
    while (true) {
      printHeader("Admin");
      System.out.println("1) Approve KYC request");
      System.out.println("2) Reject KYC request");
      System.out.println("3) Block user");
      System.out.println("4) Unblock user");
      System.out.println("5) Reverse ledger entry");
      System.out.println("6) List billers");
      System.out.println("7) Create biller");
      System.out.println("8) Update biller");
      System.out.println("9) Disable biller");
      System.out.println("10) Enable biller");
      System.out.println("11) Run settlement reconciliation");
      System.out.println("12) Backend config (fee, limit, velocity)");
      System.out.println("0) Back");
      String choice = readLine("Admin> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          approveKyc();
          break;
        case "2":
          rejectKyc();
          break;
        case "3":
          blockUser();
          break;
        case "4":
          unblockUser();
          break;
        case "5":
          reverseLedgerEntry();
          break;
        case "6":
          adminListBillers();
          break;
        case "7":
          createBiller();
          break;
        case "8":
          updateBiller();
          break;
        case "9":
          setBillerActive(false);
          break;
        case "10":
          setBillerActive(true);
          break;
        case "11":
          runReconciliation();
          break;
        case "12":
          adminConfigMenu();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-12.");
          break;
      }
    }
  }

  private void approveKyc() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    String kycRequestId = readUuid("KYC request ID", lastKycRequestId);
    if (kycRequestId == null) {
      return;
    }
    lastKycRequestId = kycRequestId;
    send("POST", "/api/v1/admin/kyc/" + kycRequestId + "/approve", null, null, true);
  }

  private void rejectKyc() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    String kycRequestId = readUuid("KYC request ID", lastKycRequestId);
    if (kycRequestId == null) {
      return;
    }
    lastKycRequestId = kycRequestId;
    String rejectionReason = readReason("Rejection reason (1-500 chars)", 1, 500);
    if (rejectionReason == null) {
      return;
    }
    JsonBody body = new JsonBody().put("rejectionReason", rejectionReason);
    send(
        "POST",
        "/api/v1/admin/kyc/" + kycRequestId + "/reject",
        body.build(),
        null,
        true);
  }

  private void blockUser() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    String targetUserId = readUuid("User ID to block", lastRegisteredUserId);
    if (targetUserId == null) {
      return;
    }
    String reason = readReason("Block reason (10-500 chars)", 10, 500);
    if (reason == null) {
      return;
    }
    JsonBody body = new JsonBody().put("reason", reason);
    send("POST", "/api/v1/admin/users/" + targetUserId + "/block", body.build(), null, true);
  }

  private void unblockUser() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    String targetUserId = readUuid("User ID to unblock", lastRegisteredUserId);
    if (targetUserId == null) {
      return;
    }
    String reason = readReason("Unblock reason (10-500 chars)", 10, 500);
    if (reason == null) {
      return;
    }
    JsonBody body = new JsonBody().put("reason", reason);
    send("POST", "/api/v1/admin/users/" + targetUserId + "/unblock", body.build(), null, true);
  }

  private void reverseLedgerEntry() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    String ledgerEntryId = readUuid("Ledger entry ID", null);
    if (ledgerEntryId == null) {
      return;
    }
    String reason = readReason("Reversal reason (1-500 chars)", 1, 500);
    if (reason == null) {
      return;
    }
    JsonBody body = new JsonBody().put("reason", reason);
    send(
        "POST",
        "/api/v1/admin/ledger-entries/" + ledgerEntryId + "/reverse",
        body.build(),
        null,
        true);
  }

  private void createBiller() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    printHeader("Create biller");
    String actorId = resolveActorId();
    if (actorId == null) {
      return;
    }
    String code = readRequired("Biller code (e.g. NEWCO)");
    if (code == null) {
      return;
    }
    String name = readRequired("Biller name");
    if (name == null) {
      return;
    }
    String category = readRequired("Category (e.g. UTILITY)");
    if (category == null) {
      return;
    }
    String apiVersion = readOptional("API version", "v1");
    if (apiVersion == null) {
      return;
    }
    String feeType =
        readPattern(
            "Fee type (FIXED, PERCENTAGE, TIERED)",
            FEE_TYPE,
            "Fee type must be FIXED, PERCENTAGE, or TIERED.",
            "FIXED");
    if (feeType == null) {
      return;
    }

    JsonBody body =
        new JsonBody()
            .put("code", code.trim().toUpperCase(Locale.ROOT))
            .put("name", name)
            .put("category", category)
            .put("apiVersion", apiVersion)
            .put("feeType", feeType.toUpperCase(Locale.ROOT));
    send(
        "POST",
        "/api/admin/billers",
        body.build(),
        Map.of("X-Actor-Id", actorId),
        true);
  }

  private void updateBiller() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    printHeader("Update biller");
    String actorId = resolveActorId();
    if (actorId == null) {
      return;
    }
    String code = readRequired("Biller code");
    if (code == null) {
      return;
    }
    String name = readRequired("New name");
    if (name == null) {
      return;
    }
    String category = readRequired("New category");
    if (category == null) {
      return;
    }
    String apiVersion = readOptional("New API version", "v1");
    if (apiVersion == null) {
      return;
    }

    JsonBody body =
        new JsonBody().put("name", name).put("category", category).put("apiVersion", apiVersion);
    send(
        "PUT",
        "/api/admin/billers/" + encode(code.trim().toUpperCase(Locale.ROOT)),
        body.build(),
        Map.of("X-Actor-Id", actorId),
        true);
  }

  private void setBillerActive(boolean active) {
    if (!ensureRole("ADMIN")) {
      return;
    }
    printHeader(active ? "Enable biller" : "Disable biller");
    String actorId = resolveActorId();
    if (actorId == null) {
      return;
    }
    String code = readRequired("Biller code");
    if (code == null) {
      return;
    }
    String action = active ? "enable" : "disable";
    send(
        "POST",
        "/api/admin/billers/" + encode(code.trim().toUpperCase(Locale.ROOT)) + "/" + action,
        null,
        Map.of("X-Actor-Id", actorId),
        true);
  }

  private String resolveActorId() {
    if (userId != null && !userId.isBlank()) {
      System.out.println("Using X-Actor-Id: " + userId + " (current user ID).");
      return userId;
    }
    return readRequired("X-Actor-Id (audit actor ID)");
  }

  private void runReconciliation() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    printHeader("Run settlement reconciliation");
    String billerCode = readRequired("Biller code (e.g. ELECTROCO)");
    if (billerCode == null) {
      return;
    }
    String dateInput = readOptional("Settlement date (YYYY-MM-DD)", LocalDate.now().toString());
    if (dateInput == null) {
      return;
    }
    if (!isValidLocalDate(dateInput)) {
      System.out.println("Invalid settlement date: " + dateInput);
      return;
    }
    String csvPath = readOptional("Settlement CSV file path (blank for inline single row)", "");
    if (csvPath == null) {
      return;
    }
    String csvContent;
    if (csvPath.isBlank()) {
      String paymentReference = readRequired("paymentReference");
      if (paymentReference == null) {
        return;
      }
      String billerReference = readRequired("billerReference");
      if (billerReference == null) {
        return;
      }
      BigDecimal amount = readDecimal("amount", null, 2);
      if (amount == null) {
        return;
      }
      if (amount.signum() <= 0) {
        System.out.println("amount must be greater than zero.");
        return;
      }
      String status =
          readPattern(
              "status (SETTLED or FAILED)",
              Pattern.compile("SETTLED|FAILED", Pattern.CASE_INSENSITIVE),
              "Status must be SETTLED or FAILED.",
              "SETTLED");
      if (status == null) {
        return;
      }
      csvContent =
          "paymentReference,billerReference,amount,status\n"
              + paymentReference
              + ","
              + billerReference
              + ","
              + amount.toPlainString()
              + ","
              + status.toUpperCase(Locale.ROOT);
    } else {
      try {
        csvContent = Files.readString(Path.of(csvPath), StandardCharsets.UTF_8);
      } catch (InvalidPathException ex) {
        System.out.println("Invalid CSV path: " + ex.getMessage());
        return;
      } catch (IOException ex) {
        System.out.println("Could not read CSV file: " + ex.getMessage());
        return;
      }
    }
    JsonBody body =
        new JsonBody()
            .put("billerCode", billerCode.trim().toUpperCase(Locale.ROOT))
            .put("settlementDate", dateInput)
            .put("csvContent", csvContent);
    send("POST", "/api/v1/admin/reconciliation/run", body.build(), null, true);
  }

  private void adminConfigMenu() {
    while (true) {
      printHeader("Backend config");
      System.out.println("1) View fee config");
      System.out.println("2) Update fee config");
      System.out.println("3) View limit config");
      System.out.println("4) Update limit config");
      System.out.println("5) View velocity config");
      System.out.println("6) Update velocity config");
      System.out.println("0) Back");
      String choice = readLine("Config> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          viewFeeConfig();
          break;
        case "2":
          updateFeeConfig();
          break;
        case "3":
          viewLimitConfig();
          break;
        case "4":
          updateLimitConfig();
          break;
        case "5":
          viewVelocityConfig();
          break;
        case "6":
          updateVelocityConfig();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-6.");
          break;
      }
    }
  }

  private void viewFeeConfig() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    send("GET", "/api/v1/admin/fee-config", null, null, true);
  }

  private void updateFeeConfig() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    printHeader("Update fee config");
    BigDecimal fixedFee = readDecimal("fixedFee (EGP)", "2.50", 2);
    if (fixedFee == null) {
      return;
    }
    BigDecimal percentageRate =
        readDecimal("percentageRate (fraction, e.g. 0.015 = 1.5%)", "0.015", -1);
    if (percentageRate == null) {
      return;
    }
    if (percentageRate.compareTo(BigDecimal.ONE) > 0) {
      System.out.println("percentageRate must be between 0 and 1.");
      return;
    }
    BigDecimal minPercentageFee = readDecimal("minPercentageFee (EGP)", "1.00", 2);
    if (minPercentageFee == null) {
      return;
    }
    BigDecimal tierThreshold = readDecimal("tierThreshold (EGP)", "200.00", 2);
    if (tierThreshold == null) {
      return;
    }
    BigDecimal lowTierFee = readDecimal("lowTierFee (EGP)", "2.00", 2);
    if (lowTierFee == null) {
      return;
    }
    BigDecimal highTierFee = readDecimal("highTierFee (EGP)", "4.00", 2);
    if (highTierFee == null) {
      return;
    }
    String promoBillerCode = readOptional("promoBillerCode (blank for none)", "");
    if (promoBillerCode == null) {
      return;
    }
    String promoStart = readOptional("promoStart (YYYY-MM-DD; blank for none)", "");
    if (promoStart == null) {
      return;
    }
    String promoEnd = readOptional("promoEnd (YYYY-MM-DD; blank for none)", "");
    if (promoEnd == null) {
      return;
    }
    if (!promoStart.isBlank() && !isValidLocalDate(promoStart)) {
      System.out.println("Invalid promoStart: " + promoStart);
      return;
    }
    if (!promoEnd.isBlank() && !isValidLocalDate(promoEnd)) {
      System.out.println("Invalid promoEnd: " + promoEnd);
      return;
    }
    boolean hasPromoCode = !promoBillerCode.isBlank();
    if (hasPromoCode && (promoStart.isBlank() || promoEnd.isBlank())) {
      System.out.println("promoStart and promoEnd are required when promoBillerCode is set.");
      return;
    }
    if (!hasPromoCode && (!promoStart.isBlank() || !promoEnd.isBlank())) {
      System.out.println("promoStart and promoEnd require promoBillerCode.");
      return;
    }
    if (hasPromoCode && LocalDate.parse(promoEnd).isBefore(LocalDate.parse(promoStart))) {
      System.out.println("promoEnd must not be before promoStart.");
      return;
    }
    BigDecimal commissionRate =
        readDecimal("commissionRate (fraction, e.g. 0.40 = 40%)", "0.40", -1);
    if (commissionRate == null) {
      return;
    }
    if (commissionRate.compareTo(BigDecimal.ONE) > 0) {
      System.out.println("commissionRate must be between 0 and 1.");
      return;
    }
    JsonBody body =
        new JsonBody()
            .put("fixedFee", fixedFee)
            .put("percentageRate", percentageRate)
            .put("minPercentageFee", minPercentageFee)
            .put("tierThreshold", tierThreshold)
            .put("lowTierFee", lowTierFee)
            .put("highTierFee", highTierFee)
            .put("promoBillerCode", emptyToNull(promoBillerCode))
            .put("promoStart", emptyToNull(promoStart))
            .put("promoEnd", emptyToNull(promoEnd))
            .put("commissionRate", commissionRate);
    send("PUT", "/api/v1/admin/fee-config", body.build(), null, true);
  }

  private void viewLimitConfig() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    send("GET", "/api/v1/admin/limit-config", null, null, true);
  }

  private void updateLimitConfig() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    printHeader("Update limit config");
    BigDecimal minSinglePayment = readDecimal("minSinglePayment (EGP)", "5.00", 2);
    if (minSinglePayment == null) {
      return;
    }
    BigDecimal maxSinglePayment = readDecimal("maxSinglePayment (EGP)", "10000.00", 2);
    if (maxSinglePayment == null) {
      return;
    }
    BigDecimal basicDailyLimit = readDecimal("basicDailyLimit (EGP)", "5000.00", 2);
    if (basicDailyLimit == null) {
      return;
    }
    BigDecimal verifiedDailyLimit = readDecimal("verifiedDailyLimit (EGP)", "30000.00", 2);
    if (verifiedDailyLimit == null) {
      return;
    }
    BigDecimal terminalDailyLimit = readDecimal("terminalDailyLimit (EGP)", "30000.00", 2);
    if (terminalDailyLimit == null) {
      return;
    }
    if (maxSinglePayment.compareTo(minSinglePayment) < 0) {
      System.out.println("maxSinglePayment must be greater than or equal to minSinglePayment.");
      return;
    }
    if (verifiedDailyLimit.compareTo(basicDailyLimit) < 0) {
      System.out.println("verifiedDailyLimit must be greater than or equal to basicDailyLimit.");
      return;
    }
    JsonBody body =
        new JsonBody()
            .put("minSinglePayment", minSinglePayment)
            .put("maxSinglePayment", maxSinglePayment)
            .put("basicDailyLimit", basicDailyLimit)
            .put("verifiedDailyLimit", verifiedDailyLimit)
            .put("terminalDailyLimit", terminalDailyLimit);
    send("PUT", "/api/v1/admin/limit-config", body.build(), null, true);
  }

  private void viewVelocityConfig() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    send("GET", "/api/v1/admin/velocity-config", null, null, true);
  }

  private void updateVelocityConfig() {
    if (!ensureRole("ADMIN")) {
      return;
    }
    printHeader("Update velocity config");
    Integer maxAttempts = readInt("maxAttempts", 5, 1, Integer.MAX_VALUE);
    if (maxAttempts == null) {
      return;
    }
    Integer windowSeconds = readInt("windowSeconds", 60, 1, Integer.MAX_VALUE);
    if (windowSeconds == null) {
      return;
    }
    Integer blockMinutes = readInt("blockMinutes", 10, 1, Integer.MAX_VALUE);
    if (blockMinutes == null) {
      return;
    }
    JsonBody body =
        new JsonBody()
            .put("maxAttempts", maxAttempts.intValue())
            .put("windowSeconds", windowSeconds.intValue())
            .put("blockMinutes", blockMinutes.intValue());
    send("PUT", "/api/v1/admin/velocity-config", body.build(), null, true);
  }

  private void callbackMenu() {
    while (true) {
      printHeader("Demo / Callback helper");
      System.out.println("1) Send success callback for last payment reference");
      System.out.println("2) Send failed callback for last payment reference");
      System.out.println("3) Send custom callback");
      System.out.println("4) Re-send last callback (duplicate test)");
      System.out.println("5) View callback settings");
      System.out.println("6) Change/clear cached webhook secret");
      System.out.println("0) Back");
      String choice = readLine("Callback> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          sendSuccessCallback();
          break;
        case "2":
          sendFailedCallback();
          break;
        case "3":
          sendCustomCallback();
          break;
        case "4":
          sendDuplicateCallback();
          break;
        case "5":
          showCallbackSettings();
          break;
        case "6":
          changeWebhookSecret();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-6.");
          break;
      }
    }
  }

  private void sendSuccessCallback() {
    String reference = promptPaymentReference();
    if (reference == null) {
      return;
    }
    String providerTxId = readOptional("providerTxId", defaultProviderTxId());
    if (providerTxId == null) {
      return;
    }
    sendCallback(reference, "success", providerTxId, null);
  }

  private void sendFailedCallback() {
    String reference = promptPaymentReference();
    if (reference == null) {
      return;
    }
    String providerTxId = readOptional("providerTxId", defaultProviderTxId());
    if (providerTxId == null) {
      return;
    }
    String reason = readOptional("Failure reason", "TopUpNet reported top-up failure");
    if (reason == null) {
      return;
    }
    sendCallback(reference, "failed", providerTxId, reason);
  }

  private void sendCustomCallback() {
    String reference = promptPaymentReference();
    if (reference == null) {
      return;
    }
    String status = readOptional("Status (success or failed)", "success");
    if (status == null) {
      return;
    }
    if (!status.equalsIgnoreCase("success") && !status.equalsIgnoreCase("failed")) {
      System.out.println(
          "Note: only success/failed are normalized; other statuses are accepted but ignored by the handler.");
    }
    String providerTxId = readOptional("providerTxId (blank for none)", "");
    if (providerTxId == null) {
      return;
    }
    String reason = readOptional("Reason (blank for none)", "");
    if (reason == null) {
      return;
    }
    sendCallback(reference, status.trim().toLowerCase(Locale.ROOT), providerTxId, reason);
  }

  private void sendDuplicateCallback() {
    if (lastCallbackReference == null) {
      System.out.println("No previous callback is stored. Send one first.");
      return;
    }
    System.out.println(
        "Re-sending identical callback payload for reference "
            + lastCallbackReference
            + " (status="
            + orNone(lastCallbackStatus)
            + ").");
    sendCallback(
        lastCallbackReference, lastCallbackStatus, lastCallbackProviderTxId, lastCallbackReason);
  }

  private void showCallbackSettings() {
    printHeader("Callback settings");
    System.out.println("Endpoint: POST " + baseUrl + "/api/v1/callbacks/topupnet");
    System.out.println("Header:   " + WEBHOOK_SECRET_HEADER + " (required on this branch)");
    String envSecret = System.getenv("TOPUPNET_WEBHOOK_SECRET");
    if (webhookSecret != null && !webhookSecret.isBlank()) {
      System.out.println("Secret:   <cached in this session, hidden>");
    } else if (envSecret != null && !envSecret.isBlank()) {
      System.out.println(
          "Secret:   TOPUPNET_WEBHOOK_SECRET is configured in the environment (used automatically)");
    } else {
      System.out.println(
          "Secret:   <not set; next callback will prompt with hint "
              + DEFAULT_WEBHOOK_SECRET_HINT
              + ">");
    }
    System.out.println("Last callback: " + describeLastCallback());
    System.out.println("Last payment reference: " + orNone(lastPaymentReference));
  }

  private void changeWebhookSecret() {
    String input = readOptional("New webhook secret (blank = clear cached value)", "");
    if (input == null) {
      return;
    }
    if (input.isBlank()) {
      webhookSecret = null;
      System.out.println(
          "Cached webhook secret cleared. The next callback will use TOPUPNET_WEBHOOK_SECRET or prompt.");
    } else {
      webhookSecret = input;
      System.out.println("Webhook secret cached for this session (hidden).");
    }
  }

  private void sendCallback(
      String reference, String status, String providerTxId, String reason) {
    String secret = getWebhookSecret();
    if (secret == null) {
      return;
    }
    String normalizedProviderTxId = emptyToNull(providerTxId);
    String normalizedReason = emptyToNull(reason);
    JsonBody body =
        new JsonBody()
            .put("reference", reference)
            .put("status", status)
            .put("providerTxId", normalizedProviderTxId)
            .put("reason", normalizedReason);
    ApiResponse response =
        send(
            "POST",
            "/api/v1/callbacks/topupnet",
            body.build(),
            Map.of(WEBHOOK_SECRET_HEADER, secret),
            false);
    if (response != null && response.ok()) {
      lastCallbackReference = reference;
      lastCallbackStatus = status;
      lastCallbackProviderTxId = normalizedProviderTxId;
      lastCallbackReason = normalizedReason;
    }
  }

  private String getWebhookSecret() {
    if (webhookSecret != null && !webhookSecret.isBlank()) {
      return webhookSecret;
    }
    String envValue = System.getenv("TOPUPNET_WEBHOOK_SECRET");
    if (envValue != null && !envValue.isBlank()) {
      webhookSecret = envValue.trim();
      System.out.println("Using webhook secret from TOPUPNET_WEBHOOK_SECRET (hidden).");
      return webhookSecret;
    }
    String input =
        readOptional(
            "X-TopUpNet-Webhook-Secret (dev hint: " + DEFAULT_WEBHOOK_SECRET_HINT + ")",
            DEFAULT_WEBHOOK_SECRET_HINT);
    if (input == null) {
      return null;
    }
    webhookSecret = input;
    return webhookSecret;
  }

  private String promptPaymentReference() {
    String reference = readOptional("Payment reference", lastPaymentReference);
    if (reference == null || reference.isBlank()) {
      System.out.println("Payment reference is required. Complete a payment first or type one.");
      return null;
    }
    return reference.trim();
  }

  private String defaultProviderTxId() {
    return "TOP-CLI-"
        + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
  }

  private void configMenu() {
    while (true) {
      printHeader("CLI settings");
      System.out.println("1) Change base URL");
      System.out.println("2) View active settings");
      System.out.println("0) Back");
      String choice = readLine("Config> ");
      if (choice == null) {
        return;
      }
      switch (choice.trim()) {
        case "1":
          changeBaseUrl();
          break;
        case "2":
          showActiveSettings();
          break;
        case "0":
          return;
        case "":
          break;
        default:
          System.out.println("Unknown option. Enter 0-2.");
          break;
      }
    }
  }

  private void changeBaseUrl() {
    String input = readOptional("New base URL", baseUrl);
    if (input == null) {
      return;
    }
    try {
      baseUrl = normalizeBaseUrl(input);
      System.out.println("Base URL set to " + baseUrl);
    } catch (IllegalArgumentException ex) {
      System.out.println("Invalid base URL: " + ex.getMessage());
    }
  }

  private void showActiveSettings() {
    printHeader("Active settings");
    System.out.println("Base URL:        " + baseUrl);
    System.out.println("Connect timeout: " + CONNECT_TIMEOUT.toSeconds() + "s");
    System.out.println("Request timeout: " + REQUEST_TIMEOUT.toSeconds() + "s");
    if (token == null) {
      System.out.println("Session:         not logged in");
    } else {
      System.out.println(
          "Session:         "
              + orNone(role)
              + " / "
              + orNone(identifier)
              + " / JWT "
              + maskToken(token));
    }
    System.out.println("Last payment:    " + orNone(lastPaymentReference));
    System.out.println("Last idem key:   " + orNone(lastIdempotencyKey));
    System.out.println("Last KYC ID:     " + orNone(lastKycRequestId));
    System.out.println("Last callback:   " + describeLastCallback());
    String envBaseUrl = System.getenv("PAYLINK_BASE_URL");
    System.out.println(
        "PAYLINK_BASE_URL: "
            + (envBaseUrl == null || envBaseUrl.isBlank() ? "<not set>" : envBaseUrl));
    String envSecret = System.getenv("TOPUPNET_WEBHOOK_SECRET");
    System.out.println(
        "TOPUPNET_WEBHOOK_SECRET: "
            + (envSecret == null || envSecret.isBlank() ? "<not set>" : maskSecret(envSecret)));
  }

  private boolean ensureAuth() {
    if (token == null || token.isBlank()) {
      System.out.println("No active session. Use Auth > Login first.");
      return false;
    }
    return true;
  }

  private boolean ensureRole(String expectedRole) {
    if (!ensureAuth()) {
      return false;
    }
    if (role != null && !role.equalsIgnoreCase(expectedRole)) {
      System.out.println(
          "Note: current role is "
              + role
              + ", but this endpoint expects "
              + expectedRole
              + ". Sending the request anyway so you can see the server response.");
    }
    return true;
  }

  private String promptIdempotencyKey() {
    System.out.println(
        "Idempotency key: press Enter for a new UUID, type 'r' to reuse the last key, or paste a key.");
    if (lastIdempotencyKey != null) {
      System.out.println("Last key: " + lastIdempotencyKey);
    }
    String input = readLine("idempotencyKey> ");
    if (input == null) {
      return null;
    }
    String trimmed = input.trim();
    String key;
    if (trimmed.isEmpty()) {
      key = UUID.randomUUID().toString();
    } else if (trimmed.equalsIgnoreCase("r")) {
      if (lastIdempotencyKey == null) {
        System.out.println("No last key is stored; generating a new UUID.");
        key = UUID.randomUUID().toString();
      } else {
        key = lastIdempotencyKey;
      }
    } else {
      key = trimmed;
    }
    if (key.isBlank() || key.length() > 128) {
      System.out.println("Idempotency key must be non-blank and at most 128 characters.");
      return null;
    }
    lastIdempotencyKey = key;
    System.out.println("Using idempotencyKey=" + key);
    return key;
  }

  private void printReplayHint(ApiResponse response) {
    if (response == null) {
      return;
    }
    Object json = parseJsonOrNull(response.body);
    String replay = findString(json, "idempotentReplay");
    if ("true".equalsIgnoreCase(replay)) {
      System.out.println(
          "Idempotent replay: the server returned the original result (HTTP "
              + response.status
              + ").");
    } else if (response.status == 201) {
      System.out.println("Created a new operation (HTTP 201).");
    }
  }

  private String readMaxLength(String prompt, int maxLength) {
    while (true) {
      String input = readRequired(prompt);
      if (input == null) {
        return null;
      }
      if (input.length() <= maxLength) {
        return input;
      }
      System.out.println("Value must be at most " + maxLength + " characters.");
    }
  }

  private String readPattern(
      String prompt, Pattern pattern, String errorMessage, String defaultValue) {
    while (true) {
      String suffix =
          (defaultValue == null || defaultValue.isEmpty()) ? "" : " [" + defaultValue + "]";
      String input = readLine(prompt + suffix + ": ");
      if (input == null) {
        return null;
      }
      String trimmed = input.trim();
      if (trimmed.isEmpty()) {
        if (defaultValue == null || defaultValue.isEmpty()) {
          System.out.println("A value is required.");
          continue;
        }
        trimmed = defaultValue;
      }
      if (pattern.matcher(trimmed).matches()) {
        return trimmed;
      }
      System.out.println(errorMessage);
    }
  }

  private String readUuid(String prompt, String defaultValue) {
    while (true) {
      String suffix =
          (defaultValue == null || defaultValue.isEmpty()) ? "" : " [" + defaultValue + "]";
      String input = readLine(prompt + suffix + ": ");
      if (input == null) {
        return null;
      }
      String trimmed = input.trim();
      if (trimmed.isEmpty()) {
        if (defaultValue == null || defaultValue.isEmpty()) {
          System.out.println("A value is required.");
          continue;
        }
        trimmed = defaultValue;
      }
      try {
        return UUID.fromString(trimmed).toString();
      } catch (IllegalArgumentException ex) {
        System.out.println("Invalid UUID: " + trimmed);
      }
    }
  }

  private BigDecimal readAmount(String prompt, BigDecimal defaultValue) {
    return readAmount(prompt, defaultValue, null);
  }

  private BigDecimal readAmount(String prompt, BigDecimal defaultValue, BigDecimal minimum) {
    while (true) {
      String input =
          readOptional(prompt, defaultValue == null ? null : defaultValue.toPlainString());
      if (input == null) {
        return null;
      }
      try {
        BigDecimal amount = new BigDecimal(input);
        if (amount.signum() <= 0) {
          System.out.println("Amount must be greater than zero.");
          continue;
        }
        if (amount.stripTrailingZeros().scale() > 2) {
          System.out.println("Amount must have at most 2 decimal places.");
          continue;
        }
        if (minimum != null && amount.compareTo(minimum) < 0) {
          System.out.println("Amount must be at least " + minimum.toPlainString() + ".");
          continue;
        }
        return amount;
      } catch (NumberFormatException ex) {
        System.out.println("Invalid amount: " + input);
      }
    }
  }

  private BigDecimal readDecimal(String prompt, String defaultValue, int maxScale) {
    while (true) {
      String suffix =
          (defaultValue == null || defaultValue.isEmpty()) ? "" : " [" + defaultValue + "]";
      String input = readLine(prompt + suffix + ": ");
      if (input == null) {
        return null;
      }
      String trimmed = input.trim();
      if (trimmed.isEmpty()) {
        if (defaultValue == null || defaultValue.isEmpty()) {
          System.out.println("A value is required.");
          continue;
        }
        trimmed = defaultValue;
      }
      try {
        BigDecimal value = new BigDecimal(trimmed);
        if (value.signum() < 0) {
          System.out.println("Value must not be negative.");
          continue;
        }
        if (maxScale >= 0 && value.stripTrailingZeros().scale() > maxScale) {
          System.out.println("Value must have at most " + maxScale + " decimal places.");
          continue;
        }
        return value;
      } catch (NumberFormatException ex) {
        System.out.println("Invalid number: " + trimmed);
      }
    }
  }

  private String readReason(String prompt, int minLength, int maxLength) {
    while (true) {
      String input = readRequired(prompt);
      if (input == null) {
        return null;
      }
      if (input.length() >= minLength && input.length() <= maxLength) {
        return input;
      }
      System.out.println(
          "Reason must be between " + minLength + " and " + maxLength + " characters.");
    }
  }

  private Integer readInt(String prompt, int defaultValue, int min, int max) {
    while (true) {
      String input = readLine(prompt + " [" + defaultValue + "]: ");
      if (input == null) {
        return null;
      }
      String trimmed = input.trim();
      if (trimmed.isEmpty()) {
        return defaultValue;
      }
      try {
        int value = Integer.parseInt(trimmed);
        if (value < min || value > max) {
          System.out.println("Enter a value between " + min + " and " + max + ".");
          continue;
        }
        return value;
      } catch (NumberFormatException ex) {
        System.out.println("Invalid number: " + trimmed);
      }
    }
  }

  private String readPassword(String prompt) {
    Console console = System.console();
    if (console != null) {
      char[] chars = console.readPassword("%s: ", prompt);
      if (chars == null) {
        return null;
      }
      String value = new String(chars);
      Arrays.fill(chars, '\0');
      return value;
    }
    System.out.println("(No console available; password input will be visible.)");
    return readLine(prompt + ": ");
  }

  private String readRequired(String prompt) {
    while (true) {
      String input = readLine(prompt + ": ");
      if (input == null) {
        return null;
      }
      String trimmed = input.trim();
      if (!trimmed.isEmpty()) {
        return trimmed;
      }
      System.out.println("A value is required.");
    }
  }

  private String readOptional(String prompt, String defaultValue) {
    String suffix =
        (defaultValue == null || defaultValue.isEmpty()) ? "" : " [" + defaultValue + "]";
    String input = readLine(prompt + suffix + ": ");
    if (input == null) {
      return null;
    }
    String trimmed = input.trim();
    return trimmed.isEmpty() ? defaultValue : trimmed;
  }

  private String readLine(String prompt) {
    System.out.print(prompt);
    if (!scanner.hasNextLine()) {
      System.out.println();
      return null;
    }
    return scanner.nextLine();
  }

  private ApiResponse send(
      String method, String path, String body, Map<String, String> headers, boolean auth) {
    return send(method, path, body, headers, auth, true);
  }

  private ApiResponse send(
      String method,
      String path,
      String body,
      Map<String, String> headers,
      boolean auth,
      boolean showRequestBody) {
    String url = baseUrl + path;
    System.out.println();
    System.out.println("-> " + method + " " + url);
    if (body != null) {
      if (showRequestBody) {
        System.out.println("Request body:");
        System.out.println(prettyJson(body));
      } else {
        System.out.println("Request body: <hidden (contains credentials)>");
      }
    }
    if (headers != null && !headers.isEmpty()) {
      for (Map.Entry<String, String> entry : headers.entrySet()) {
        String value =
            entry.getKey().equalsIgnoreCase(WEBHOOK_SECRET_HEADER)
                ? "<hidden>"
                : entry.getValue();
        System.out.println("Request header: " + entry.getKey() + ": " + value);
      }
    }

    HttpRequest.Builder builder;
    try {
      builder = HttpRequest.newBuilder(URI.create(url)).timeout(REQUEST_TIMEOUT);
    } catch (IllegalArgumentException ex) {
      System.out.println("Invalid URL: " + ex.getMessage());
      return null;
    }
    builder.header("Accept", "application/json");
    if (body != null) {
      builder.header("Content-Type", "application/json");
      builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
    } else {
      builder.method(method, HttpRequest.BodyPublishers.noBody());
    }
    if (auth) {
      if (token == null || token.isBlank()) {
        System.out.println("No active JWT. Log in first.");
        return null;
      }
      builder.header("Authorization", valueOrDefault(tokenType, "Bearer") + " " + token);
    }
    if (headers != null) {
      for (Map.Entry<String, String> entry : headers.entrySet()) {
        builder.header(entry.getKey(), entry.getValue());
      }
    }

    try {
      HttpResponse<String> response =
          httpClient.send(
              builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      System.out.println("<- HTTP " + response.statusCode());
      System.out.println(prettyJson(response.body()));
      return new ApiResponse(response.statusCode(), response.body());
    } catch (HttpConnectTimeoutException ex) {
      System.out.println(
          "Connection timeout: could not connect to "
              + baseUrl
              + " within "
              + CONNECT_TIMEOUT.toSeconds()
              + "s. Is the backend running?");
    } catch (HttpTimeoutException ex) {
      System.out.println(
          "Request timeout: no response within " + REQUEST_TIMEOUT.toSeconds() + "s.");
    } catch (ConnectException ex) {
      System.out.println(
          "Connection refused: "
              + baseUrl
              + ". Start the Spring Boot app (and PostgreSQL/Docker) first.");
    } catch (IOException ex) {
      System.out.println("I/O error: " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      System.out.println("Request interrupted.");
    }
    return null;
  }

  private static Object parseJsonOrNull(String body) {
    if (body == null || body.isBlank()) {
      return null;
    }
    try {
      return JsonParser.parse(body);
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private static String findString(Object value, String field) {
    if (value instanceof Map<?, ?> map) {
      Object direct = map.get(field);
      String directString = scalarToString(direct);
      if (directString != null) {
        return directString;
      }
      for (Object child : map.values()) {
        String found = findString(child, field);
        if (found != null) {
          return found;
        }
      }
    } else if (value instanceof List<?> list) {
      for (Object child : list) {
        String found = findString(child, field);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private static String scalarToString(Object value) {
    if (value instanceof String text) {
      return text;
    }
    if (value instanceof BigDecimal number) {
      return number.toPlainString();
    }
    if (value instanceof Boolean bool) {
      return Boolean.toString(bool);
    }
    if (value instanceof Integer number) {
      return Integer.toString(number);
    }
    if (value instanceof Long number) {
      return Long.toString(number);
    }
    if (value instanceof Double number) {
      return Double.toString(number);
    }
    return null;
  }

  private static Map<String, String> decodeJwtClaims(String jwt) {
    Map<String, String> claims = new LinkedHashMap<>();
    try {
      String[] parts = jwt.split("\\.");
      if (parts.length < 2) {
        return claims;
      }
      String payload = parts[1];
      int remainder = payload.length() % 4;
      if (remainder == 2) {
        payload = payload + "==";
      } else if (remainder == 3) {
        payload = payload + "=";
      }
      byte[] decoded = Base64.getUrlDecoder().decode(payload);
      Object json = JsonParser.parse(new String(decoded, StandardCharsets.UTF_8));
      if (json instanceof Map<?, ?> map) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
          String scalar = scalarToString(entry.getValue());
          if (scalar != null) {
            claims.put(String.valueOf(entry.getKey()), scalar);
          }
        }
      }
    } catch (RuntimeException ignored) {
      // Display-only fallback. Login should not fail just because claims could not be decoded.
    }
    return claims;
  }

  private static String maskToken(String value) {
    if (value == null || value.isBlank()) {
      return "<none>";
    }
    if (value.length() <= 24) {
      return "**** (length " + value.length() + ")";
    }
    return value.substring(0, 8)
        + "..."
        + value.substring(value.length() - 6)
        + " (length "
        + value.length()
        + ")";
  }

  private static String maskSecret(String value) {
    if (value == null || value.isBlank()) {
      return "<not set>";
    }
    return "<set, length " + value.length() + ">";
  }

  private static String prettyJson(String raw) {
    if (raw == null || raw.isBlank()) {
      return "<empty body>";
    }
    try {
      Object value = JsonParser.parse(raw);
      StringBuilder out = new StringBuilder();
      writePretty(value, out, 0);
      return out.toString();
    } catch (IllegalArgumentException ex) {
      return raw;
    }
  }

  private static void writePretty(Object value, StringBuilder out, int level) {
    if (value instanceof Map<?, ?> map) {
      if (map.isEmpty()) {
        out.append("{}");
        return;
      }
      out.append("{\n");
      int index = 0;
      for (Map.Entry<?, ?> entry : map.entrySet()) {
        indent(out, level + 1);
        out.append(quote(String.valueOf(entry.getKey()))).append(": ");
        writePretty(entry.getValue(), out, level + 1);
        if (++index < map.size()) {
          out.append(',');
        }
        out.append('\n');
      }
      indent(out, level);
      out.append('}');
    } else if (value instanceof List<?> list) {
      if (list.isEmpty()) {
        out.append("[]");
        return;
      }
      out.append("[\n");
      for (int i = 0; i < list.size(); i++) {
        indent(out, level + 1);
        writePretty(list.get(i), out, level + 1);
        if (i + 1 < list.size()) {
          out.append(',');
        }
        out.append('\n');
      }
      indent(out, level);
      out.append(']');
    } else if (value instanceof String text) {
      out.append(quote(text));
    } else if (value instanceof BigDecimal number) {
      out.append(number.toPlainString());
    } else if (value instanceof Boolean bool) {
      out.append(bool);
    } else if (value == null) {
      out.append("null");
    } else {
      out.append(quote(String.valueOf(value)));
    }
  }

  private static void indent(StringBuilder out, int level) {
    out.append("  ".repeat(level));
  }

  private static String quote(String value) {
    return "\"" + jsonEscape(value) + "\"";
  }

  private static String jsonEscape(String value) {
    StringBuilder escaped = new StringBuilder(value.length() + 16);
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '"':
          escaped.append("\\\"");
          break;
        case '\\':
          escaped.append("\\\\");
          break;
        case '\b':
          escaped.append("\\b");
          break;
        case '\f':
          escaped.append("\\f");
          break;
        case '\n':
          escaped.append("\\n");
          break;
        case '\r':
          escaped.append("\\r");
          break;
        case '\t':
          escaped.append("\\t");
          break;
        default:
          if (c < 0x20) {
            escaped.append(String.format("\\u%04x", (int) c));
          } else {
            escaped.append(c);
          }
          break;
      }
    }
    return escaped.toString();
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
  }

  private static boolean isValidInstant(String value) {
    try {
      Instant.parse(value);
      return true;
    } catch (DateTimeParseException ex) {
      return false;
    }
  }

  private static boolean isValidLocalDate(String value) {
    try {
      LocalDate.parse(value);
      return true;
    } catch (DateTimeParseException ex) {
      return false;
    }
  }

  private static boolean isExpiredCardExpiry(String expiryMonthYear) {
    int month = Integer.parseInt(expiryMonthYear.substring(0, 2));
    int year = 2000 + Integer.parseInt(expiryMonthYear.substring(3, 5));
    YearMonth cardExpiry = YearMonth.of(year, month);
    YearMonth currentMonth = YearMonth.from(ZonedDateTime.now(ZoneId.of("Africa/Cairo")));
    return cardExpiry.isBefore(currentMonth);
  }

  private static long parseLong(String value, long fallback) {
    if (value == null || value.isBlank()) {
      return fallback;
    }
    try {
      return Long.parseLong(value);
    } catch (NumberFormatException ex) {
      return fallback;
    }
  }

  private static String valueOrDefault(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value;
  }

  private static String emptyToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private static String orNone(String value) {
    return value == null || value.isBlank() ? "<none>" : value;
  }

  private static final class ApiResponse {
    private final int status;
    private final String body;

    private ApiResponse(int status, String body) {
      this.status = status;
      this.body = body;
    }

    private boolean ok() {
      return status >= 200 && status < 300;
    }
  }

  private static final class JsonBody {
    private final StringBuilder out = new StringBuilder("{");

    private JsonBody put(String key, String value) {
      if (value == null) {
        return this;
      }
      append(key, quote(value));
      return this;
    }

    private JsonBody put(String key, BigDecimal value) {
      if (value == null) {
        return this;
      }
      append(key, value.toPlainString());
      return this;
    }

    private JsonBody put(String key, int value) {
      append(key, Integer.toString(value));
      return this;
    }

    private void append(String key, String rawValue) {
      if (out.length() > 1) {
        out.append(',');
      }
      out.append(quote(key)).append(':').append(rawValue);
    }

    private String build() {
      return out.append('}').toString();
    }
  }

  private static final class JsonParser {
    private final String source;
    private int position;

    private JsonParser(String source) {
      this.source = source;
    }

    private static Object parse(String source) {
      JsonParser parser = new JsonParser(source);
      Object value = parser.parseValue();
      parser.skipWhitespace();
      if (!parser.isAtEnd()) {
        throw parser.error("Unexpected trailing content");
      }
      return value;
    }

    private Object parseValue() {
      skipWhitespace();
      if (isAtEnd()) {
        throw error("Unexpected end of input");
      }
      char c = source.charAt(position);
      return switch (c) {
        case '{' -> parseObject();
        case '[' -> parseArray();
        case '"' -> parseString();
        case 't' -> parseLiteral("true", Boolean.TRUE);
        case 'f' -> parseLiteral("false", Boolean.FALSE);
        case 'n' -> parseLiteral("null", null);
        default -> {
          if (c == '-' || isDigit(c)) {
            yield parseNumber();
          }
          throw error("Unexpected character: " + c);
        }
      };
    }

    private Map<String, Object> parseObject() {
      expect('{');
      Map<String, Object> result = new LinkedHashMap<>();
      skipWhitespace();
      if (consume('}')) {
        return result;
      }
      while (true) {
        skipWhitespace();
        if (!peek('"')) {
          throw error("Expected a string key");
        }
        String key = parseString();
        skipWhitespace();
        expect(':');
        Object value = parseValue();
        result.put(key, value);
        skipWhitespace();
        if (consume('}')) {
          return result;
        }
        expect(',');
      }
    }

    private List<Object> parseArray() {
      expect('[');
      List<Object> result = new ArrayList<>();
      skipWhitespace();
      if (consume(']')) {
        return result;
      }
      while (true) {
        result.add(parseValue());
        skipWhitespace();
        if (consume(']')) {
          return result;
        }
        expect(',');
      }
    }

    private String parseString() {
      expect('"');
      StringBuilder result = new StringBuilder();
      while (!isAtEnd()) {
        char c = source.charAt(position++);
        if (c == '"') {
          return result.toString();
        }
        if (c == '\\') {
          if (isAtEnd()) {
            throw error("Unterminated escape sequence");
          }
          char escaped = source.charAt(position++);
          switch (escaped) {
            case '"':
              result.append('"');
              break;
            case '\\':
              result.append('\\');
              break;
            case '/':
              result.append('/');
              break;
            case 'b':
              result.append('\b');
              break;
            case 'f':
              result.append('\f');
              break;
            case 'n':
              result.append('\n');
              break;
            case 'r':
              result.append('\r');
              break;
            case 't':
              result.append('\t');
              break;
            case 'u':
              if (position + 4 > source.length()) {
                throw error("Incomplete unicode escape");
              }
              String hex = source.substring(position, position + 4);
              try {
                result.append((char) Integer.parseInt(hex, 16));
              } catch (NumberFormatException ex) {
                throw error("Invalid unicode escape: \\u" + hex);
              }
              position += 4;
              break;
            default:
              throw error("Invalid escape sequence: \\" + escaped);
          }
        } else if (c < 0x20) {
          throw error("Unescaped control character in string");
        } else {
          result.append(c);
        }
      }
      throw error("Unterminated string");
    }

    private BigDecimal parseNumber() {
      int start = position;
      if (peek('-')) {
        position++;
      }
      while (!isAtEnd() && isDigit(source.charAt(position))) {
        position++;
      }
      if (!isAtEnd() && source.charAt(position) == '.') {
        position++;
        while (!isAtEnd() && isDigit(source.charAt(position))) {
          position++;
        }
      }
      if (!isAtEnd() && (source.charAt(position) == 'e' || source.charAt(position) == 'E')) {
        position++;
        if (!isAtEnd()
            && (source.charAt(position) == '+' || source.charAt(position) == '-')) {
          position++;
        }
        while (!isAtEnd() && isDigit(source.charAt(position))) {
          position++;
        }
      }
      String token = source.substring(start, position);
      try {
        return new BigDecimal(token);
      } catch (NumberFormatException ex) {
        throw error("Invalid number: " + token);
      }
    }

    private Object parseLiteral(String literal, Object value) {
      if (!source.startsWith(literal, position)) {
        throw error("Expected " + literal);
      }
      position += literal.length();
      return value;
    }

    private void skipWhitespace() {
      while (!isAtEnd()) {
        char c = source.charAt(position);
        if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
          position++;
        } else {
          break;
        }
      }
    }

    private void expect(char expected) {
      if (isAtEnd() || source.charAt(position) != expected) {
        throw error("Expected '" + expected + "'");
      }
      position++;
    }

    private boolean consume(char expected) {
      if (!isAtEnd() && source.charAt(position) == expected) {
        position++;
        return true;
      }
      return false;
    }

    private boolean peek(char expected) {
      return !isAtEnd() && source.charAt(position) == expected;
    }

    private boolean isAtEnd() {
      return position >= source.length();
    }

    private IllegalArgumentException error(String message) {
      return new IllegalArgumentException(
          "Invalid JSON at position " + position + ": " + message);
    }

    private static boolean isDigit(char c) {
      return c >= '0' && c <= '9';
    }
  }
}
