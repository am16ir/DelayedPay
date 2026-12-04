**Problem Summary in my own words:**  
We are required to design and implement backend of  a fintech app called PayLink which is similar to Vodafone Cash and instaPay ,With all requirements are given and stated,System expected behaviour and System Constraints, the app allow users to pay their bills without going to billers offices saving their time and effort,With a small fee service per payment  
**User Stories:**

* **User Story \#1**

| User Story ID |  US-01 |
| :---- | :---- |
| **User Story Name**  | Customer Registration and EGP Wallet Initialization |
| **Priority** | **Must** |
| **Actors** | Prospective Customer (Unregistered Individual) |
| **Description** | **As a** prospective customer in Egypt at least 16 years of age, **I want** to register for a PayLink account using my full name, 11-digit Egyptian mobile number, 14-digit National ID, and password, **So that** I can immediately obtain an active "Basic" verification level profile with a 5,000.00 EGP daily utility bill payment limit and a single initialized EGP wallet. |
| **Pre condition** | The prospective customer is at least 16 years of age. Neither the submitted 11-digit Egyptian mobile number nor the 14-digit National ID is already associated with an existing PayLink customer profile. PayLink registration and wallet provisioning services are operational. |
| **Post condition** | **On Success:** A unique customer profile is created and **immediately activated** at the **"Basic"** verification level without requiring OTP or manual KYC verification (manual KYC applies only when upgrading to the "Verified" tier under FR-2). The customer profile's daily payment limit is set to exactly **5,000.00 EGP**, applying strictly to **utility bill payments** and resetting daily at **00:00 EET**. Strictly **one** active **EGP** wallet is created and linked to the customer profile with an initial **available balance** of **0.00 EGP** (reflecting zero recorded ledger entries per FR-5) and an initial **held balance** of **0.00 EGP**, governed by exact decimal monetary rules. **On Failure:** No customer profile, EGP wallet, or ledger entry is created, and no partial state is retained.  |
| **Acceptance Criteria** | **Given** an unregistered individual at least 16 years old provides a valid full name, a unique 11-digit Egyptian mobile number, a unique 14-digit National ID, and a valid password, **When** the registration request is processed, **Then** the system immediately activates a customer profile at the **"Basic"** verification level (without OTP or manual KYC), sets a **5,000.00 EGP** daily limit for utility bill payments (resetting at **00:00 EET**), and provisions strictly one linked **EGP** wallet with an available balance of **0.00 EGP** (reflecting zero recorded ledger entries per FR-5) and a held balance of **0.00 EGP**. |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1-The prospective customer submits their full name, 11-digit Egyptian mobile number, 14-digit National ID, and password to register for PayLink. |  |
|  | 2-The system validates that all four mandatory fields are present and validly formatted, verifies from the 14-digit National ID that the individual is at least 16 years old, and confirms that neither the mobile number nor the National ID matches an existing profile. |
|  | 3-The system creates and immediately activates the customer profile at the **"Basic"** verification level (without requiring OTP or manual KYC) and configures a **5,000.00 EGP** daily payment limit applicable strictly to utility bill payments, resetting daily at **00:00 EET**. |
|  | 4-The system provisions strictly one linked **EGP** wallet configured with exact decimal monetary rules (rejecting inputs exceeding 2 decimal places and rounding system-calculated percentages such as the 1.5% mobile top-up fee to 2 decimal places using `HALF_UP`) with an available balance of **0.00 EGP** (reflecting zero recorded ledger entries per FR-5) and a held balance of **0.00 EGP**. |
|  | 5-The system confirms immediate account activation and returns the active "Basic" tier status, daily utility bill payment limit, and wallet balance summary to the customer. |

  **Exceptional Scenario** 

  **1\)**

|                       Actor Action | System Response |
| :---- | ----- |
| 1-The prospective customer submits a 14-digit Egyptian National ID indicating an age below 16 years. |  |
|  | 2-The system evaluates the birth date encoded in the National ID during eligibility validation and determines that the applicant is under 16 years of age. |
|  | 3-The system rejects the registration request due to age ineligibility and leaves the system state unchanged. |

  **2\)**

|                       Actor Action | System Response |
| :---- | ----- |
| 1-The prospective customer submits valid, unique registration details meeting all eligibility rules. |  |
|  | 2-The system creates the customer profile, but encounters an internal failure while provisioning the single EGP wallet.  |
|  | 3-The system aborts the transaction, reverts the customer profile creation to preserve atomicity, and informs the customer that registration could not be completed. |

* **User Story \#2**

| User Story ID | US-02 |
| :---- | :---- |
| **User Story Name**  | Customer Verification Tier Upgrade ("Basic" to "Verified") |
| **Priority** | Should |
| **Actors** | **Primary Actor:** Registered Customer (Individual holding an active "Basic" PayLink profile) **Secondary Actor:** PayLink Administrator (Authorized Operations/Compliance Reviewer) |
| **Description** | **As a** registered PayLink customer with an active "Basic" verification level profile, **I want** to submit my Know Your Customer (KYC) verification artifacts (front and back images of my 14-digit Egyptian National ID and a live selfie) for manual review and approval by an authorized PayLink Administrator, **So that** my profile is permanently upgraded to the "Verified" tier, immediately raising my total daily utility bill payment limit from 5,000.00 EGP to 30,000.00 EGP (resetting daily at 00:00 EET) while ensuring all state-changing KYC actions (submission, approval, and rejection) are recorded in an append-only audit log. |
| **Pre condition** | The customer holds an existing, active PayLink profile at the **"Basic"** verification level (registered under US-01 with a verified minimum age of 16 years, a unique 11-digit Egyptian mobile number, a unique 14-digit National ID, and a single linked EGP wallet). The customer's profile is in an **Active** operational state (neither manually blocked nor temporarily velocity-blocked). The customer does not currently have an open KYC upgrade request in a **Pending Review** state, and has accumulated fewer than **3** rejected KYC upgrade attempts on the current calendar day (in EET). The reviewing individual is a single authenticated **PayLink Administrator** possessing explicit authorization to perform manual KYC verification reviews, and is not the owner of the target customer profile (self-review is prohibited). PayLink identity verification, limit management, and append-only audit logging services are operational.  |
| **Post condition** | **On KYC Upgrade Request Submission:** A KYC upgrade request is created in the **Pending Review** state referencing valid document metadata for the front and back images of the customer's 14-digit Egyptian National ID and a live selfie. The customer's profile remains at the **"Basic"** verification level with a **5,000.00 EGP** daily utility bill payment limit until review completion. An entry is recorded in the append-only audit log per **FR-25**, capturing the state-changing submission action, the customer's actor ID, and the timestamp in EET. **On Approved Upgrade (Success):** The customer's profile verification level transitions from **"Basic"** to **"Verified"** on a **permanent** basis with no periodic expiration. The customer's total daily payment limit for **utility bill payments** is immediately raised from **5,000.00 EGP** to **30,000.00 EGP** using exact decimal representation, while retaining any utility bill payment amount already spent earlier that same day (for example, if **3,000.00 EGP** was spent while at the "Basic" tier, **27,000.00 EGP** remains available until the **00:00 EET** daily reset). The KYC upgrade request transitions to a terminal **Approved** state. The customer's single linked EGP wallet, its current available and held balances, and all prior ledger entries remain intact and unaltered. An entry is recorded in the append-only audit log per **FR-25** upon single authorized administrator sign-off, capturing the state-changing approval action, the administrator's actor ID, the target customer's identifier, and the timestamp in EET. **On Rejected KYC Review:** The customer's profile remains at the **"Basic"** verification level with a daily utility bill payment limit of **5,000.00 EGP** (resetting daily at **00:00 EET**). The KYC upgrade request transitions to a terminal **Rejected** state with the documented rejection reason attached, and the customer's same-day rejected attempt count increments by 1 (allowing immediate re-submission provided no request is currently in **Pending Review** and fewer than 3 rejections have occurred that day). An entry is recorded in the append-only audit log per **FR-25**, capturing the state-changing rejection action, the administrator's actor ID, the target customer's identifier, the timestamp in EET, and the documented rejection reason. **On Validation, Authorization, or System Failure:** No change occurs to the customer's verification tier, daily utility bill payment limit, or wallet state, and no unlogged state mutation is committed. |
| **Acceptance Criteria** | **AC-1: KYC Upgrade Request Submission and Append-Only Audit Logging Given** an active customer profile at the **"Basic"** verification level with no open KYC upgrade request in **Pending Review** and fewer than **3** rejected KYC attempts on the current day, **When** the customer submits valid document references/metadata for the front and back images of their 14-digit Egyptian National ID and a live selfie consistent with their registered identity, **Then** the system creates a KYC upgrade request in the **Pending Review** state, records the submission action with the customer's actor ID and EET timestamp in the append-only audit log per **FR-25**, and keeps the customer profile at the **"Basic"** tier with a **5,000.00 EGP** daily utility bill payment limit until review completion. **AC-2: Single-Admin Manual KYC Approval, Permanent Tier Upgrade, and Intra-Day Limit Calculation Given** an active **"Basic"** customer profile has a KYC upgrade request in the **Pending Review** state, **When** a single authorized PayLink Administrator (who is not the owner of the target customer profile) submits an approval decision for that KYC request, **Then** the system permanently updates the customer's verification level to **"Verified"** (with no periodic expiration), immediately raises their total daily utility bill payment limit from **5,000.00 EGP** to **30,000.00 EGP** (resetting daily at **00:00 EET**) while retaining any utility bill payment amount already spent earlier that same day (so remaining daily allowance equals `30,000.00 EGP` minus cumulative same-day utility bill spend), preserves their existing EGP wallet balances and ledger history, and records the approval action in the append-only audit log per **FR-25**. |

**Scenarios** 

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The active "Basic" customer initiates a verification tier upgrade and submits valid document references/metadata for the front and back images of their 14-digit Egyptian National ID and a live selfie. |  |
|  | 2- The system verifies that the customer's profile is active, currently at the **"Basic"** verification level, has no open request in **Pending Review**, has fewer than **3** rejected attempts on the current day, and that all three required KYC artifact references/metadata are complete and consistent with the registered 14-digit National ID. |
|  | 3- Within a single atomic operation, the system creates a KYC upgrade request in the **Pending Review** state, records the submission action (customer actor ID and EET timestamp) in the append-only audit log per **FR-25**, retains the customer at the **"Basic"** tier with the **5,000.00 EGP** daily utility bill payment limit during review, and confirms submission receipt to the customer. |
| 4- A single authorized PayLink Administrator (who is not the owner of the customer profile) retrieves and inspects the submitted National ID (front and back) and live selfie artifacts (read-only viewing, which is not recorded in the audit log), verifies them against the customer's registered profile attributes, and submits an **Approval** decision. |  |
|  | 5- The system validates the single administrator's authorization role, verifies that the administrator is not reviewing their own personal customer account, and confirms that the customer profile remains in an **Active** state at the **"Basic"** tier. |
|  | 6- Within a single atomic operation, the system transitions the KYC request to **Approved**, **permanently** upgrades the customer's verification level from **"Basic"** to **"Verified"** (with no periodic expiration), immediately raises the total daily utility bill payment limit from **5,000.00 EGP** to **30,000.00 EGP** (resetting daily at **00:00 EET**) using exact decimal representation while retaining any utility bill payment amount already spent earlier that same day (e.g., if **3,000.00 EGP** was spent earlier that day, **27,000.00 EGP** remains available until **00:00 EET**), preserves the existing EGP wallet balances, and appends the administrative approval entry (administrator actor ID and EET timestamp) to the append-only audit log per **FR-25**. |
|  | 7- The system confirms the completed upgrade to the PayLink Administrator and notifies the customer that their profile is now permanently **"Verified"** with a **30,000.00 EGP** daily utility bill payment limit (less any amount already spent that day). |

**Exceptional Scenario** 

**\- Customer Account Is Blocked or Suspended**

|                       Actor Action | System Response |
| :---- | ----- |
| 1- A customer whose profile is **Blocked** attempts to initiate a KYC upgrade request, or an administrator attempts to approve a pending KYC request for a profile that became **Blocked** after submission (or for a profile that is already **"Verified"**).  |  |
|  | 2- The system evaluates the operational status and current tier of the customer profile and detects the restriction or duplicate upgrade attempt. |
|  | 3- The system halts processing, rejects the upgrade attempt, and leaves the profile's verification tier and daily payment limit unchanged. |

**User Story \#3**

| User Story ID | US-03 |
| :---- | :---- |
| **User Story Name**  | Customer Wallet Balance and Transaction History Retrieval |
| **Priority** | Must |
| **Actors** |  Registered Customer (Individual holding a PayLink profile and linked EGP wallet) |
| **Description** | **As a** registered PayLink customer with an authenticated profile (whether active or blocked) and a single linked EGP wallet, **I want** to view my EGP wallet's available balance (computed strictly from settled ledger entries), my held balance (funds reserved for in-progress payments), and my complete paginated and filterable transaction history since wallet creation, **So that** I have an accurate, real-time view of my spendable funds, reserved funds, and past financial activity in exact EGP amounts. |
| **Pre condition** | The customer holds an existing PayLink profile (created under US-01) in either an **Active** or **Blocked** operational state, linked to strictly one **EGP** wallet. The requester has an active, valid authenticated session tied to that customer profile. PayLink wallet, ledger computation, and transaction history services are operational. |
| **Post condition** | **On Success:** The customer receives the current state of their single linked **EGP** wallet, including: **Available Balance:** Dynamically computed strictly as the exact sum of all **settled** recorded ledger entries for the wallet (never read from a directly overwritten balance field per **FR-5**), formatted to exact 2-decimal precision (e.g., `0.00 EGP`). **Held Balance:** The exact sum of funds currently reserved for active in-progress payments (in `FundsHeld`, `SentToBiller`, or `Unknown` states) on the wallet, formatted to exact 2-decimal precision (e.g., `0.00 EGP`). **Transaction History:** All historical transaction records since wallet creation (with no time-window cutoff), sorted by default newest first (reverse chronological by EET timestamp), paginated (default **20** items per page, maximum **100** items per page), and optionally filtered by transaction type and/or date range. Active payments with held funds (`FundsHeld`, `SentToBiller`, `Unknown`) appear in the history marked as **"Held / In-Progress"** until settled (`Completed`) or refunded (`Refunded`). Each record includes: unique reference ID, transaction type (`Top-Up`, `Bill Payment`, `Refund`), direction (`Credit` or `Debit`), principal amount, fee amount, total amount, status, counterparty/biller name, and EET timestamp, with all monetary figures represented using exact 2-decimal precision (no floating-point values). No ledger entries, wallet balances, or customer profile attributes are mutated by this read-only inquiry. **On Failure:** No balance or transaction history data is disclosed to unauthorized or unauthenticated requesters, and no partial or estimated monetary figures are returned. |
| **Acceptance Criteria** | **Given an authenticated registered customer has settled ledger entries and/or active payments with reserved funds (`FundsHeld`, `SentToBiller`, or `Unknown`) on their single EGP wallet, When the customer requests to view their wallet balances and transaction history, Then the system dynamically computes the available balance strictly as the exact sum of all settled recorded ledger entries (never using a directly overwritten balance per FR-5), computes the held balance from funds currently reserved for active in-progress payments, and returns both balances alongside the wallet's transaction history using exact 2-decimal EGP precision (no floats).** |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| **1- The authenticated registered customer requests to view their EGP wallet balances and transaction history, optionally specifying pagination parameters (default 20 items per page, up to 100\) and optional filters for transaction type (`Top-Up`, `Bill Payment`, or `Refund`) and/or EET date range.** |  |
|  | 2- The system verifies the customer's authenticated session, resolves their single linked **EGP** wallet, and validates any pagination or filter parameters. |
|  | 3- Per **FR-5**, the system computes the wallet's **available balance** strictly by summing all **settled** recorded ledger entries using exact decimal arithmetic (e.g., `1,450.75 EGP`) and calculates the **held balance** from all funds currently reserved for active in-progress payments in `FundsHeld`, `SentToBiller`, or `Unknown` states (e.g., `200.00 EGP`). |
|  | 4-The system queries all historical transaction records since wallet creation (with no time-window cutoff), applies any requested transaction type or date range filters, orders the results newest first (reverse chronological by EET timestamp), and slices the requested page (default **20** items, max **100**). |
|  | 5-For each returned transaction record, the system populates the unique reference ID, transaction type (`Top-Up`, `Bill Payment`, or `Refund`), direction (`Credit` or `Debit`), principal amount, fee amount, total amount (all to exact 2-decimal precision), status (marking active held-fund payments in `FundsHeld`, `SentToBiller`, or `Unknown` states as **"Held / In-Progress"** until settled or refunded), counterparty/biller name, and EET timestamp. |
|  | 6-The system returns the computed **available balance**, the **held balance**, and the paginated **transaction history** to the customer without modifying any ledger or wallet state. |

**User Story \#4**

| User Story ID | US-04 |
| :---- | :---- |
| **User Story Name**  | Wallet Top-Up via Simulated Card |
| **Priority** | Must |
| **Actors** | Registered Customer (Individual holding an active PayLink profile and single linked EGP wallet) |
| **Description** | **As a** registered PayLink customer with an active profile and a single linked EGP wallet, **I want** to top up my wallet via a single-step simulated payment card charge within my tier's single-transaction limits (5.00 EGP minimum; up to 5,000.00 EGP for "Basic" or 10,000.00 EGP for "Verified") with a 0.00 EGP fee and a unique idempotency key, **So that** 100% of the top-up amount is credited via a settled Credit ledger entry to increase my computed available balance and the money movement is recorded in the append-only audit log without duplicate charges.  |
| **Pre condition** | The customer holds an existing PayLink profile (at either the "Basic" or "Verified" tier) linked to strictly one **EGP** wallet. The customer's profile is in an **Active** operational state (not **Blocked** or suspended). The requester has an active, valid authenticated session tied to that customer profile. The customer possesses valid simulated card attributes (a 16-digit simulated card number, an expiry date in `MM/YY` format, and a 3-digit CVV) and a unique idempotency key for the request. PayLink simulated card processing, ledger, and append-only audit logging services are operational. |
| **Post condition** | **On Success:** The simulated payment card charge is authorized for the requested exact EGP amount with a **0.00 EGP** top-up fee. A settled **Credit** ledger entry (type: `Top-Up`, direction: `Credit`, principal: 100% of top-up amount, fee: **0.00 EGP**, total: 100% of top-up amount) is appended to the customer's EGP wallet ledger using exact 2-decimal precision, increasing the dynamically computed **available balance** by 100% of the credited amount without directly overwriting any stored balance field (per **FR-5**). The wallet's **held balance** remains unchanged. The unique idempotency key is bound to the completed top-up outcome so that any duplicate submission with the same key returns the original result without creating a second Credit ledger entry. An entry recording the money movement (customer actor ID, wallet/transaction reference, exact EGP amount, and timestamp in EET) is written to the **append-only audit log** per **FR-25**. **On Failure:** No Credit ledger entry is created, the customer's computed available balance remains unchanged, and no partial state is retained. |
| **Acceptance Criteria** | **Given** an authenticated customer with an **Active** profile and a single linked EGP wallet submits a top-up request containing a unique idempotency key, valid simulated card details (16-digit card number, `MM/YY` expiry date, and 3-digit CVV), and an exact EGP amount with at most 2 decimal places that is at least **5.00 EGP** and does not exceed **5,000.00 EGP** (for "Basic" profiles) or **10,000.00 EGP** (for "Verified" profiles), **When** the simulated card processor authorizes the payment, **Then** the system atomically applies a **0.00 EGP** fee, appends a settled **Credit** ledger entry for 100% of the top-up amount to the customer's EGP wallet (increasing the dynamically computed available balance per **FR-5** without directly overwriting balances), binds the idempotency key to the completed outcome, and writes the money movement to the append-only audit log per **FR-25**.   |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The authenticated active customer initiates a wallet top-up providing a unique idempotency key, an exact EGP amount within their tier's single-transaction bounds (e.g., `500.00 EGP`, with at most 2 decimal places), a 16-digit simulated card number, an `MM/YY` expiry date, and a 3-digit CVV.  |  |
|  | 2-The system verifies the customer's authenticated session, confirms that the profile operational status is **Active** (not **Blocked**), and checks that the unique idempotency key has not already been processed. |
|  | 3-Using exact decimal arithmetic, the system validates that the requested amount has at most 2 decimal places, is at least **5.00 EGP**, and does not exceed **5,000.00 EGP** (if "Basic") or **10,000.00 EGP** (if "Verified")—with no daily top-up count cap or maximum wallet balance cap—and validates the 16-digit card number, `MM/YY` expiry date, and 3-digit CVV format. |
|  | 4-The system submits the payment request to the simulated card processor, receives an authorization confirmation, and sets the top-up fee to **0.00 EGP**. |
|  | 5-Within a single atomic operation, the system appends a settled **Credit** ledger entry (`Top-Up`) for 100% of the exact EGP amount to the customer's single EGP wallet (per **FR-5**, increasing the computed available balance without overwriting any balance field), binds the idempotency key to the transaction result, and writes an entry for the money movement to the append-only audit log (per **FR-25**) capturing the customer actor ID, transaction reference, exact EGP amount, and EET timestamp. |
|  | 6-The system confirms the successful top-up to the customer and returns the transaction reference ID, **0.00 EGP** fee breakdown, and updated ledger-computed available balance. |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1-A customer whose profile operational status is **Blocked** attempts to initiate a simulated card top-up. |  |
|  | 2-The system detects the **Blocked** profile status, rejects the top-up request due to account restriction, and creates no ledger entry. |

* **User Story \#5**

| User Story ID | US-05 |
| :---- | :---- |
| **User Story Name**  | Wallet Top-Up via Agent Cash Deposit |
| **Priority** | Must |
| **Actors** | PayLink Cash Agent (Authorized external cash-in partner/representative) **Secondary Actor:** Registered Customer (Individual holding an active PayLink profile and single linked EGP wallet)  |
| **Description** | **As an** authorized PayLink Cash Agent receiving physical EGP cash from a registered PayLink customer, **I want** to execute a single-step cash top-up push into the customer's EGP wallet using their 11-digit Egyptian mobile number, an exact cash amount within their tier's single-transaction limits (5.00 EGP minimum; up to 5,000.00 EGP for "Basic" or 10,000.00 EGP for "Verified"), and a unique idempotency key (with out-of-band physical cash settlement and 0.00 EGP fee/commission), **So that** 100% of the cash amount is credited via a settled Credit ledger entry to increase the customer's computed available balance and the money movement is recorded in the append-only audit log. |
| **Pre condition** | The initiating user is an authenticated, active **PayLink Cash Agent** possessing explicit authorization to perform cash-in top-up operations (no pre-funded in-system agent wallet float is required, as physical cash settlement with PayLink occurs out-of-band). The target customer holds an existing PayLink profile (at either the "Basic" or "Verified" tier) in an **Active** operational state (not **Blocked** or suspended), linked to strictly one **EGP** wallet. The customer has provided their registered 11-digit Egyptian mobile number and exact physical EGP cash amount to the PayLink Cash Agent (no customer-generated OTP is required). The PayLink Cash Agent provides a unique idempotency key for the cash top-up request. PayLink agent authorization, ledger, and append-only audit logging services are operational. |
| **Post condition** | **On Success:** A settled **Credit** ledger entry (type: `Top-Up`, direction: `Credit`, principal: 100% of cash amount, fee: **0.00 EGP**, total: 100% of cash amount, counterparty: PayLink Cash Agent identifier/name) is appended to the target customer's EGP wallet ledger using exact 2-decimal precision, increasing the customer's dynamically computed **available balance** by 100% of the credited amount without directly overwriting any stored balance field (per **FR-5**). **0.00 EGP** customer fee and **0.00 EGP** agent commission are assessed (as agent commissions apply strictly to utility bill payments), and no in-system agent float balance is deducted. The customer's **held balance** remains unchanged. The unique idempotency key is bound to the completed top-up outcome so that any duplicate submission with the same key returns the original result without creating a second Credit ledger entry. An entry recording the cash-in money movement (agent actor ID, target customer/wallet identifier, transaction reference, exact EGP amount, and timestamp in EET) is written to the **append-only audit log** per **FR-25**. **On Failure:** No Credit ledger entry is created on the customer's wallet, the customer's computed available balance remains unchanged, and no partial state is retained. |
| **Acceptance Criteria** | **Given** an authenticated, authorized **PayLink Cash Agent** submits a single-step cash top-up request containing a unique idempotency key, the target **Active** customer's 11-digit Egyptian mobile number (without requiring a customer-generated OTP or pre-funded agent float), and an exact EGP amount with at most 2 decimal places that is at least **5.00 EGP** and does not exceed **5,000.00 EGP** (for "Basic" profiles) or **10,000.00 EGP** (for "Verified" profiles), **When** the system validates the agent's authorization, the customer's active profile and tier limit, the unique idempotency key, and the exact monetary amount, **Then** the system atomically applies a **0.00 EGP** customer fee and **0.00 EGP** agent commission, appends a settled **Credit** ledger entry for 100% of the cash amount to the customer's single EGP wallet (increasing the dynamically computed available balance per **FR-5** without directly overwriting balances), binds the idempotency key to the completed outcome, and writes the money movement to the append-only audit log per **FR-25**. |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The customer presents their registered 11-digit Egyptian mobile number and hands physical EGP cash (e.g., `1,000.00 EGP`) to an authorized PayLink Cash Agent (no customer-generated OTP is required).  |  |
| 2-The authenticated PayLink Cash Agent initiates a single-step cash top-up push specifying a unique idempotency key, the target customer's 11-digit Egyptian mobile number, and the exact cash amount (`1,000.00 EGP`). |  |
|  | 3-The system verifies the agent's active authentication and cash-in authorization privileges (without checking or deducting any in-system agent float, as physical cash settlement occurs out-of-band), checks that the unique idempotency key has not already been processed, and locates the target customer profile via the 11-digit Egyptian mobile number. |
|  | 4-The system confirms that the target customer profile is in an **Active** operational state (not **Blocked**) and validates using exact decimal arithmetic that the deposit amount has at most 2 decimal places, is at least **5.00 EGP**, and does not exceed **5,000.00 EGP** (if "Basic") or **10,000.00 EGP** (if "Verified")—with no daily top-up count cap or maximum wallet balance cap—applying **0.00 EGP** customer fee and **0.00 EGP** agent commission. |
|  | 5-Within a single atomic operation, the system appends a settled **Credit** ledger entry (`Top-Up`) for 100% of the exact EGP amount to the customer's single EGP wallet (per **FR-5**, increasing the computed available balance without overwriting any balance field), binds the idempotency key to the transaction result, and writes an entry for the money movement to the append-only audit log (per **FR-25**) capturing the agent actor ID, target customer identifier, transaction reference, exact EGP amount, and EET timestamp. |
|  | 6-The system returns a transaction confirmation, unique reference ID, and **0.00 EGP** fee/commission summary to the PayLink Cash Agent and reflects the updated ledger-computed available balance on the customer's wallet. |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1-An authorized agent retries or resubmits a cash top-up request using an idempotency key that already completed a prior top-up. |  |
|  | 2-The system detects the existing idempotency key and returns the original completed top-up response without creating a duplicate Credit ledger entry or altering the customer's wallet balance. |
| 3-An unauthenticated caller, a regular customer, or a suspended/unprivileged agent attempts to submit an agent cash top-up request. |  |
|  | 4-The system evaluates the caller's role and active agent privileges, rejects the request due to insufficient authorization, and creates no ledger entry. |

* **User Story \#6**

| User Story ID | US-06 |
| :---- | :---- |
| **User Story Name**  | Ledger-Based Balance Calculation and Ledger Immutability |
| **Priority** | Must |
| **Actors** | **Primary Actor:** Registered Customer (Individual initiating or receiving money movements on their single linked EGP wallet) **Secondary Actor:** PayLink Cash Agent (Authorized partner initiating cash-in money movements) **Secondary Actor:** PayLink Administrator / Support Reviewer (Authorized operations/support user permitted to post offsetting reversal ledger entries) **Secondary Actor:** Finance Auditor (Authorized internal compliance and finance reviewer auditing ledger integrity and audit logs) |
| **Description** | **As a** registered PayLink customer, authorized PayLink cash agent, authorized administrator/support reviewer, or finance auditor, **I want** every wallet balance change to be recorded exclusively as an immutable, append-only ledger entry with standardized attributes, corrections handled solely via offsetting reversal entries, concurrent debits and holds serialized per wallet, and the spendable available balance dynamically computed as `Available Balance = (Sum of Credit entries - Sum of settled Debit entries) - Active Held Balance` using exact 2-decimal precision (never directly overwritten and never falling below 0.00 EGP), **So that** held funds cannot be spent twice, all wallet balances are mathematically verifiable and tamper-proof, and every money movement or correction is fully reconciled with the append-only audit log. |
| **Pre condition** | The target customer holds an existing PayLink profile linked to strictly one **EGP** wallet (initialized with zero recorded ledger entries and a **0.00 EGP** computed available balance per US-01). The initiating, correcting, or auditing actor is authenticated and holds explicit authorization for the requested money movement, reversal entry, or financial audit operation. PayLink ledger computation, per-wallet serialization, immutability enforcement, and append-only audit logging services are operational.  |
| **Post condition** | **On Success:** Every valid completed money movement or correction appends a new, immutable ledger entry to the target EGP wallet or POS terminal ledger using exact 2-decimal precision (no floating-point representation), recording all mandatory attributes: **unique ledger entry ID**, **wallet/terminal ID**, **parent transaction reference ID**, **entry type** (`Top-Up`, `Bill Payment`, `Service Fee`, `Agent Commission`, `Refund`, or `Reversal`), **direction** (`Credit` or `Debit`), **exact 2-decimal EGP amount**, and **UTC timestamp (displayed in EET)**. In-progress fund reservations are tracked separately as `ACTIVE` records in `PAYMENT_HOLD` rather than ledger entries until captured upon `Completed` or released upon `Failed`/`Refunded`. Any correction to an erroneous committed entry is executed exclusively by an authorized **PayLink Administrator / Support Reviewer** appending a new offsetting **Reversal** ledger entry that explicitly references the **original ledger entry ID**, while leaving the original entry untouched. Outgoing debit and hold evaluations on the same wallet or terminal are atomically serialized so concurrent requests are processed sequentially, and the spendable **Available Balance** is dynamically computed strictly as: `Available Balance = (Sum of Credit entries - Sum of settled Debit entries) - Active Held Balance`, ensuring active holds immediately reduce spendable funds and the **Available Balance** never falls below **0.00 EGP** (never read from or updated via a directly overwritten balance field per **FR-5**). An entry capturing the money movement or reversal is recorded in the **append-only audit log** per **FR-25**.  **On Failure:** No ledger entry is appended, modified, or deleted; no balance is directly overwritten or driven below **0.00 EGP**; and no unlogged money movement or correction is committed. |
| **Acceptance Criteria** | **Given** an EGP wallet or POS terminal has an existing sequence of immutable settled ledger entries and active payment holds, and an authorized actor submits a valid completed money movement (`Credit` or `Debit`) or an authorized administrator/support reviewer submits an offsetting `Reversal` referencing an original ledger entry ID with an exact 2-decimal EGP amount, **When** the system atomically serializes the operation and evaluates `Available Balance = (Sum of Credit entries - Sum of settled Debit entries) - Active Held Balance` to verify that the resulting spendable balance remains greater than or equal to **0.00 EGP**, **Then** the system atomically appends a new immutable ledger entry containing the unique ledger entry ID, wallet/terminal ID, parent transaction reference ID, entry type (`Top-Up`, `Bill Payment`, `Service Fee`, `Agent Commission`, `Refund`, or `Reversal`), direction (`Credit` or `Debit`), exact 2-decimal EGP amount, and timestamp (without modifying prior entries or directly overwriting any balance field per **FR-5**), updates the dynamically computed **Available Balance**, and writes the event to the append-only audit log per **FR-25**. |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| **1- An authenticated, authorized actor initiates a valid money movement (such as a `500.00 EGP` `Credit` top-up or a `150.25 EGP` completed `Bill Payment` debit) on a customer's EGP wallet or agent's POS terminal.** |  |
|  | 2- The system acquires an atomic per-wallet/per-terminal serialization lock, validates the actor's authorization and exact 2-decimal monetary precision, and computes the prospective spendable balance using `Available Balance = (Sum of Credit entries - Sum of settled Debit entries) - Active Held Balance`, confirming that the resulting **Available Balance** remains greater than or equal to **0.00 EGP**. |
|  | 3-Within a single atomic operation, the system appends a new immutable ledger entry recording the unique ledger entry ID, wallet ID, parent transaction reference ID, entry type (`Top-Up`, `Bill Payment`, `Service Fee`, or `Agent Commission`), direction (`Credit` or `Debit`), exact 2-decimal EGP amount, and EET timestamp (without modifying prior entries or directly overwriting any balance field per **FR-5**), and records the money movement in the append-only audit log (per **FR-25**). |
|  | 4-The system dynamically computes and returns the updated **Available Balance** (`(Sum of Credit entries - Sum of settled Debit entries) - Active Held Balance`, e.g., `349.75 EGP`) and releases the per-wallet serialization lock.  |
| 5-Upon identifying an erroneous committed ledger entry, an authorized administrator/support reviewer submits a correction request referencing the original ledger entry ID.  |  |
|  | 6-Within an atomic per-wallet serialized operation, the system validates the reviewer's authorization, leaves the original ledger entry completely unaltered, appends a new offsetting **Reversal** ledger entry (type: `Reversal`, opposite `Credit`/`Debit` direction, referencing the original ledger entry ID, with all mandatory ledger attributes), updates the dynamically computed **Available Balance**, and writes the reversal action to the append-only audit log per **FR-25**. |
| 7\-An authorized Finance Auditor inspects the customer's wallet ledger and append-only audit log to verify balance accuracy, reversal traceability, and immutability. |  |
|  | 8-The system presents the complete, unaltered sequence of append-only ledger entries whose settled net sum minus active holds equals the computed **Available Balance** and reconciles with the **FR-25** append-only audit log. |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1-An authenticated user or operator attempts to directly set or overwrite a customer wallet's available balance (for example, changing the balance from `100.00 EGP` to `500.00 EGP`) without appending a corresponding ledger entry.  | 2-The system enforces **FR-5** by rejecting the direct balance mutation, preserving the ledger-and-hold computed **Available Balance** (`100.00 EGP`), and preventing any unbacked balance change. |
| 3-An authenticated user or operator attempts to edit the amount, direction, entry type, or timestamp of an already committed ledger entry, or attempts to delete a committed ledger entry from a wallet's ledger.  | 4-The system enforces strict ledger immutability, rejects the modification or deletion request, and instructs that corrections may only be performed by an authorized administrator/support reviewer posting a new offsetting **Reversal** ledger entry. |
| 5- An actor attempts to process a debit or payment hold (for example, `250.00 EGP`) that exceeds the current hold-adjusted **Available Balance** (`100.00 EGP`) | 6- Under the atomic serialization lock, the system detects that the resulting balance would fall below `0.00 EGP`, rejects the request with `INSUFFICIENT_BALANCE`, creates no hold or ledger entry, and leaves the balance unchanged. |

* **User Story \#7**

| User Story ID | US \#7 |
| :---- | :---- |
| **User Story Name**  | View Available Billers and Required Input Fields  |
| **Priority** | Must |
| **Actors** | Registered Customer  |
| **Description** | **ِِِِِ**As a registered PayLink customer I want to view the list of active billers, their supported services, and the exact input field specifications required by each biller So that I can select the intended service provider and provide valid, accurately formatted reference details before initiating a bill inquiry.   |
| **Pre condition** | \- The requester holds an active, valid authenticated session as a registered PayLink Customer. \- At least one biller is configured and enabled in the system by an Administrator.  \- PayLink Biller Catalog and Fee Configuration services are operational    |
| **Post condition** | On Success: \- The system returns a structured catalog of all currently enabled billers and their active services. \- Disabled or deactivated billers are strictly excluded from the customer-facing list. \- For each biller/service, the response includes: unique biller ID, display name, service category, dynamic input field schema (field name, label, data type, regex/format validation rules, min/max length, and required flag), and active promotional badge. \- No wallet balances, ledger entries, or biller configurations are mutated by this read-only operation. On Failure: \- Unauthenticated requests are rejected with an authorization error, and no partial or malformed biller schema metadata is exposed. |
| **Acceptance Criteria** | **AC-1: Display Enabled Billers and Dynamic Input Schemas**  \- **Given** an authenticated customer or shop agent requests the biller catalog while billers are enabled in the system, \- **When** the catalog retrieval request is processed,   \- **Then** the system returns all enabled billers along with each biller's exact required input fields and validation rules **AC-2: Exclusion of Disabled Billers (FR-6)**    \- **Given** an Administrator has disabled a biller or specific service via the admin configuration (per **FR-6**), \- **When** a customer requests the list of billers, \- **Then** the disabled biller or service does not appear in the returned list. |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The authenticated customer navigates to the "Pay Bills" section and requests the list of available billers.  |  |
|  | 2- The system verifies the requester's authenticated session and queries the Biller Catalog service for all billers and services with an Enabled status (per **FR-6**).  |
|  | 3- For each enabled biller the system retrieves its dynamic input field definitions (field keys, labels, data types, regex patterns, and length constraints) and checks if any active promotional period applies (per **FR-16**).  |
|  | 4- The system returns the formatted list of enabled billers and their required input field schemas to the client interface without modifying any system state.  |
| 5- The customer selects a specific biller , and the client renders the exact required input fields for subsequent bill inquiry (per **FR-8**).  |  |

  **Exceptional Scenarios**

  **E-1: No Enabled Billers Available**  

|                       Actor Action | System Response |
| :---- | ----- |
| 1- An authenticated customer requests the list of billers when all configured billers have been disabled by an Administrator (or none have been added yet  |  |
|  | 2- The system queries the Biller Catalog and finds zero enabled billers.  |
|  | 3- The system returns an empty list (`[]`) with a clear informational status indicating that no billers are currently available for payment.  |

	

* **User Story \#8**

| User Story ID | US \#8 |
| :---- | :---- |
| **User Story Name**  | Bill Inquiry and Fee Breakdown Preview  |
| **Priority** | Must |
| **Actors** | **Primary Actor:** Registered Customer **Secondary Actor:** External Biller System  |
| **Description** | **As a** registered PayLink customer, **I want** to submit a bill inquiry for a selected enabled biller using the required account/subscriber reference inputs so that I can view the exact bill principal amount, the calculated PayLink service fee (including any active promotional discount), and the total payable amount before confirming payment, **So that** I have full transparency into the exact charges and can verify the bill details prior to committing any wallet funds. |
| **Pre condition** | \- The requester holds an active, valid authenticated session as a registered PayLink Customer. \- The customer's profile is in an **Active** operational state (not **Blocked**). \- The target biller/service is currently **Enabled** in the PayLink catalog (per **FR-6** and **FR-7**). \- A valid fee configuration exists for the target biller (per **FR-16** and **US-16**). \- PayLink Biller Integration, Fee Engine, and the target external biller's inquiry endpoint are operational. |
| **Post condition** | **On Success:** \- The system queries the external biller adapter and retrieves the valid outstanding bill details (or validates the requested top-up amount). \- The Fee Engine computes the exact service fee using 2-decimal precision based on the biller's active configuration and promo status (per **FR-16** / **US-16**). \- A time-bound Bill Inquiry Quote (with a unique inquiryId and expiration timestamp) is persisted and returned to the requester containing: unique inquiry reference ID, biller details, subscriber/meter reference, principal bill amount, calculated service fee, promo applied indicator, total amount (principal \+ fee), and EET timestamp—all formatted to exact 2-decimal EGP precision. \- Zero funds are held or deducted from the customer's EGP wallet, and no ledger entries are created during this inquiry step. **On Failure:** \- No inquiry quote is issued, no wallet funds are held or deducted, and an actionable error notice is returned to the requester.  |
| **Acceptance Criteria** | **AC-1: Accurate Inquiry Retrieval and Fee/Total Breakdown (FR-8 & FR-16)**  \- **Given** an authenticated active customer or shop agent submits valid input fields for an enabled biller, \- **When** the external biller returns a valid bill/subscriber record, \- **Then** the system calculates the exact service fee per the biller's active fee rules (or 0.00 EGP if within an active promo period), computes Total \= Bill Amount \+ Fee using exact 2-decimal EGP arithmetic, returns the itemized breakdown (Amount, Fee, Total) along with a valid inquiry reference ID, and leaves the wallet's available and held balances unchanged. **AC-2: Rejection of Invalid Inputs or Disabled Billers (FR-6 & FR-7)** \- **Given** the requester submits malformed/missing biller input fields or targets a disabled biller, \- **When** the inquiry request is validated, \- **Then** the system rejects the request before calling the external biller and returns a clear validation error. |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The authenticated active customer selects an enabled biller and submits the required input parameters to perform a bill inquiry.  |  |
|  | 2- The system verifies the requester's authenticated session, confirms the profile is Active, verifies that the target biller is Enabled (per **FR-6**), and validates all submitted input fields against the biller's schema rules (per **FR-7**).  |
|  | 3- The system routes the inquiry request to the corresponding Biller Integration adapter (which formats the request according to that specific biller's protocol per **FR-15**) and queries the external biller.  |
|  | 4- Upon receiving a valid response from the external biller containing the due bill amount (or confirming the subscriber number for a top-up), the system invokes the Fee Engine (per **FR-16** / **US-16**) to calculate the exact service fee (0.00 EGP if in promo period; otherwise fixed, percentage with minimum, or tiered rule).  |
|  | 5- Using exact 2-decimal arithmetic, the system computes Total Amount \= Bill Amount \+ Service Fee, generates a time-bound inquiry record (inquiryId), and returns the itemized summary (Bill Amount, Service Fee, Total Amount, and subscriber details) without holding or deducting any wallet funds.  |
| 6- The customer reviews the amount, fee, and total breakdown and decides whether to proceed to payment (under **FR-9**).  |  |

  **Exceptional Scenario** 

  **E-1: External Biller Timeout or Outage (Resilience \- NFR)** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The customer initiates a bill inquiry while the target external biller is unreachable or exceeds the inquiry timeout threshold.  |  |
|  | 2- The Biller Integration adapter catches the timeout/connection failure and isolates the fault so other billers remain unaffected (per the **Resilience** NFR).  |
|  | 3- The system returns a clear temporary-unavailability error advising the user to try again later, without creating any wallet hold.  |

**User Story \#9**

| User Story ID | US \#9 |
| :---- | :---- |
| **User Story Name**  | Paying a bill |
| **Priority** | Must |
| **Actors** | Customer |
| **Description** | As a customer, I want to pay an inquired bill using my PayLink wallet so that I can settle my bills without visiting the biller's office. |
| **Pre condition** | Customer is signed in. Customer has an active wallet. Customer has successfully completed a bill inquiry. |
| **Post condition** | The payment is successfully completed. The corresponding amount is deducted from the wallet and recorded in the ledger. |
| **Acceptance Criteria** | Given the customer is signed in and has a valid bill inquiry. When the customer confirms the payment using their wallet. Then PayLink initiates the payment process. And the required funds are held in the customer's wallet. And when the biller confirms the payment, the payment becomes Completed. And the held funds are converted into a final charge. |

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| Customer confirms payment of the inquired bill using their PayLink wallet. | PayLink initiates the payment process and holds the required amount in the customer's wallet. |
| Customer waits for the payment result. | PayLink receives confirmation from the biller, marks the payment as Completed, converts the held funds into a final charge, and records the transaction in the ledger. |

**Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| Customer confirms payment of the inquired bill using their PayLink wallet. | PayLink initiates the payment process and holds the required amount in the customer's wallet. |
| The biller does not provide a conclusive payment result.  | PayLink marks the payment as Unknown and keeps the funds held until the payment outcome is determined.  |
| PayLink receives confirmation that the payment was unsuccessful.  | PayLink cancels pending retries, releases the held funds, and updates the payment status accordingly.  |
| PayLink does not receive a response from the biller. | PayLink marks the payment as Unknown and waits for reconciliation to determine the final outcome. |

* **User Story \#10**

| User Story ID | US \#10 |
| :---- | :---- |
| **User Story Name**  | Preventing duplicate payment requests  |
| **Priority** | Must |
| **Actors** | Registered Customer, Shop Agent |
| **Description** | **As a** registered customer or shop agent, **I want** PayLink to recognize repeated payment requests carrying the same idempotency key within my wallet or POS terminal scope so that I am not charged more than once for the same payment.  |
| **Pre condition** | The customer or shop agent is signed in. The payer has initiated a payment request containing a unique idempotency key scoped to their wallet or POS terminal. |
| **Post condition** | Only one payment transaction, one `PAYMENT_HOLD`, and (upon completion) one set of settled `LEDGER_ENTRY` records are created for requests sharing the same `(wallet_id / terminal_id, idempotency_key)`. Repeated requests with that key return the original payment result without creating a duplicate charge or balance deduction. |
| **Acceptance Criteria** | **Given** a customer or shop agent has submitted a payment request with an idempotency key, **When** the same request is submitted again using the same idempotency key on that wallet or POS terminal, **Then** PayLink returns the result of the original payment request, does not create another payment or hold, and does not deduct funds again. |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1-Customer submits a payment request with an idempotency key.  | 2- PayLink validates the `(wallet_id / terminal_id, idempotency_key)` uniqueness constraint, processes the payment request, and binds the key to the resulting transaction. |
| 3- Customer or shop agent submits the same payment request again using the same idempotency key. | 4- PayLink recognizes the existing idempotency key, returns the result of the original payment, and does not create another payment or deduct funds again. |

**User Story \#11**

| User Story ID | US \#11 |
| :---- | :---- |
| **User Story Name**  | Managing payment status  |
| **Priority** | Must |
| **Actors** | Registered Customer, Shop Agent, External Biller |
| **Description** | As a customer, I want PayLink to track my payment through its defined lifecycle so that I can know the current status and outcome of my payment.  |
| **Pre condition** | Customer is signed in. Customer has initiated a payment request. |
| **Post condition** | The payment reaches the appropriate status according to the biller's response. The payment status is accurately recorded.  |
| **Acceptance Criteria** | Given a payment is being processed. When the biller confirms that the payment was successful. Then the payment status changes to Completed.  |

* **Scenarios** 

  **Normal Scenario  : Payment is processed successfully or refused by the biller**

|                       Actor Action | System Response |
| :---- | ----- |
| Customer confirms the payment.  | PayLink initiates the payment and performs the required checks. |
| Required checks pass. | PayLink moves the payment through FundsHeld and SentToBiller and sends the request to the biller. |
| Biller confirms successful payment. | PayLink changes the payment status to Completed. |
| Biller refuses the payment. | PayLink changes the payment status to Failed. |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| Customer initiates a payment that fails fraud checks or has insufficient funds. | PayLink changes the payment status to Rejected. |
| Biller does not respond within the timeout period. | PayLink changes the payment status to Unknown, while keeping the funds held. |
| Biller later confirms that the payment succeeded. | PayLink changes the payment status from Unknown to Completed.  |
| Biller later confirms that the payment failed, or reconciliation determines that no payment occurred. | PayLink changes the payment status from Unknown to Failed.  |

* **User Story \#12**

| User Story ID | US \#12 |
| :---- | :---- |
| **User Story Name**  | Managing funds during payment |
| **Priority** | Must |
| **Actors** | Registered Customer, Shop Agent |
| **Description** | As a customer, I want PayLink to hold the required funds before processing my payment and release them if the payment fails so that my wallet balance remains accurate.  |
| **Pre condition** | Customer is signed in. Customer has initiated a payment. Customer has sufficient available balance. |
| **Post condition** | An ACTIVE hold record is created in PAYMENT\_HOLD (reducing the dynamically computed available balance on the customer's EGP wallet or the shop agent's POS terminal float). Upon Completed payment, the hold is captured and settled debit entries are appended to LEDGER\_ENTRY; upon Failed payment, the hold is released (status updated to Refunded) and the reserved amount returns to available balance without posting settled debit entries. |
| **Acceptance Criteria** | AC\#1  Given a payment is in Initiated status and the paying EGP wallet or POS terminal float has sufficient available balance to cover the total amount (bill amount \+ fee), When PayLink processes the payment, Then PayLink records an ACTIVE hold in PAYMENT\_HOLD (reducing the computed available balance), updates the payment status to FundsHeld, and only then sends the payment request to the biller. \========================================================= AC\#2  Given a payment transitions to Failed while its funds are held, When PayLink releases the hold, Then the PAYMENT\_HOLD status becomes RELEASED, the held total is restored to the computed available balance without creating settled debit ledger entries, and the payment status becomes Refunded.  |

* **Scenarios** 

  **Normal Scenario  :** 

|                       Actor Action | System Response |
| :---- | ----- |
| Customer initiates a payment with sufficient available wallet balance.  | PayLink records an ACTIVE hold for the payment total (bill amount \+ fee) in PAYMENT\_HOLD—reducing the computed available balance on the customer's wallet or agent's POS terminal—and updates the payment status to FundsHeld before sending the request to the biller. |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| PayLink receives confirmation that the payment has failed.  | PayLink releases the held funds back to the customer's available balance and updates the payment status to Refunded.  |


* **User Story \#13**

| User Story ID | US \#13 |
| :---- | :---- |
| **User Story Name**  | Retry of unknown payment state |
| **Priority** | Must |
| **Actors** | Registered Customer, Shop Agent, External Biller |
| **Description** | As a customer, I want a payment that times out to be re-checked with the biller automatically, so that my payment is resolved correctly without me paying again.  |
| **Pre condition** | The payment is in SentToBiller for a live biller. Funds are held. |
| **Post condition** | After a re-query answer it is Completed or Failed; otherwise it stays Unknown and waits for reconciliation. |
| **Acceptance Criteria** | Given a payment in SentToBiller for a biller When the biller does not answer within 10 seconds Then the payment becomes Unknown and the system re-queries the biller up to 3 times (after 1, 5 and 15 minutes) until it gets a final answer |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| The biller does not answer within 10 seconds. |  |
|  | The payment becomes Unknown. The funds stay held. |
| One minute later, nothing has changed. |  |
|  | The system re-queries the biller.  |
| The biller answers "paid". |  |
|  | The payment becomes Completed. |
| Or during a re-query, the biller answers "refused".  |  |
|  | The payment becomes Failed. |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| The biller does not answer within 10 seconds. |  |
|  | The payment becomes Unknown. The funds stay held. |
| The biller gives no answer to the re-queries after 1, 5 and 15 minutes. | The system stops re-querying. The payment stays Unknown, with funds held, and waits for reconciliation. |

* **User Story \#14**

| User Story ID | US \#14 |
| :---- | :---- |
| **User Story Name**  | Accept TopUpNet callbacks and ignore duplicates  |
| **Priority** | Must |
| **Actors** | TopUpNet (External Biller) |
| **Description** | As PayLink, I want to accept TopUpNet's asynchronous callbacks and ignore duplicate ones, so that each mobile top-up payment is completed or failed only once. |
| **Pre condition** | A mobile top-up payment was sent to TopUpNet and TopUpNet replied "accepted". The payment is in SentToBiller or Unknown, with an ACTIVE hold in PAYMENT\_HOLD. |
| **Post condition** | If the callback reports "success", the PAYMENT\_HOLD is captured (CAPTURED), settled debit entries are appended to LEDGER\_ENTRY, and the payment status becomes Completed. If the callback reports "failed", the hold is released (RELEASED) and the payment transitions to Failed \-\> Refunded. Any duplicate callback (identified via unique biller\_callback\_id or terminal payment state) is ignored and logged without mutating balances or ledger entries. |
| **Acceptance Criteria** | Given a mobile top-up payment waiting for TopUpNet's result When TopUpNet sends a callback for it, once or more than once Then the first callback sets the payment to Completed ("success") or Failed ("failed"), and any later callback for the same payment is ignored and logged |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| TopUpNet replies "accepted" to the payment request. | The payment stays SentToBiller with funds held.  |
| Minutes later, TopUpNet calls the callback URL with "success". | The payment becomes Completed. |
| OR TopUpNet calls the callback URL with "failed". | The payment becomes Failed. |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| TopUpNet calls the callback with "success". | The payment becomes Completed. |
| TopUpNet calls the callback again with "success". | The payment is not changed again. The duplicate is ignored and logged. |

**User Story \#15**

| User Story ID | US \#15 |
| :---- | :---- |
| **User Story Name**  | Support billers with different formats  |
| **Priority** | Must |
| **Actors** | Registered Customer, Shop Agent, External Billers (ElectroCo, AquaCo, TopUpNet, NetCo) |
| **Description** | As a registered customer or shop agent, I want to pay bills to ElectroCo, AquaCo, TopUpNet, and NetCo through a unified interface, so that I do not have to care how each external biller protocol works behind the scenes. |
| **Pre condition** | The biller is active in the catalog. The customer has a payable bill or a top-up request for that biller.  |
| **Post condition** | The inquiry and the payment are sent to the biller in its own format, and its response is understood by PayLink. |
| **Acceptance Criteria** | Given an active biller (ElectroCo, AquaCo, TopUpNet, or NetCo), When a customer or shop agent runs an inquiry or pays a bill for that biller, Then PayLink communicates with it in its own protocol and format, and returns a uniform response regardless of which biller is used. |

**Scenarios** 

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| Customer or shop agent performs a bill inquiry or initiates a payment for an active biller (ElectroCo, AquaCo, TopUpNet, or NetCo). | PayLink communicates with the selected biller using its specific protocol and request format.   |
| Biller returns a response.  | PayLink interprets the biller's response and presents the corresponding result to the customer in a consistent format, regardless of the selected biller.  |

* **User Story \#16**

| User Story ID | US-16 |
| :---- | :---- |
| **User Story Name**  | Calculate Service Fee and Agent Commission |
| **Priority** | Must |
| **Actors** | Registered Customer, Shop Agent, PayLink Administrator |
| **Description** | **As a Customer** or Shop Agent, I want the system to calculate the service fee from configurable per-biller rules (including promotional periods) and compute a 40% agent commission on completed agent payments, so that payments are charged accurately and agents earn the right commission.  |
| **Pre condition** | The fee configuration exists: fixed fee, percentage rate, minimum fee, tier threshold and tier fees, promo biller, promo start and end dates, and commission rate. The bill amount is within the single-payment limit (5 to 10,000 EGP) and the user's daily limit (5,000 EGP basic / 30,000 EGP verified). The target biller is identified (ElectroCo, AquaCo, TopUpNet, or NetCo). |
| **Post condition** | The fee is calculated using exact decimal arithmetic (2 decimal places, HALF\_UP)—or set to 0.00 EGP if an active promotion applies to the biller—and stored on the payment record. Total \= bill amount \+ fee, and this total is reserved as an ACTIVE hold in PAYMENT\_HOLD (reducing the dynamically computed available balance on the customer's EGP wallet or the agent's POS terminal). When the payment reaches Completed, the hold is captured and settled debit ledger entries are appended; if the payment was initiated via an agent's POS terminal, a Credit ledger entry (entry\_type \= 'Agent Commission') equal to 40% of the fee (rounded HALF\_UP) is appended to that POS terminal's ledger (or 0.00 EGP / no commission entry when the fee is 0.00 EGP during a promotion). If the payment ends Failed or Refunded, the hold is released and no commission is created. |
| **Acceptance Criteria** | **Given** a payment to ElectroCo or AquaCo outside the promo period, **when** the fee is calculated, **then** the fee is 2.50 EGP. **Given** a TopUpNet payment of 200 EGP, **When** the fee is calculated, **Then** the fee is 3.00 EGP (1.5%). **Given** a TopUpNet payment of 10 EGP, **when** the fee is calculated, **then** the fee is 1.00 EGP (minimum applied, since 1.5% \= 0.15). **Given** a NetCo payment of 200 EGP or less, **when** the fee is calculated, **then** the fee is 2 EGP. **Given** a NetCo payment above 200 EGP, **When** the fee is calculated, **Then** the fee is 4 EGP. **Given** a biller is configured as the promo biller and the current date is between the promo start and end dates, **When** a payment to that biller is made, **Then** the fee is 0 EGP. **Given** the promo period has ended or not yet started, **When** a payment to the promo biller is made, **Then** the normal fee applies. **Given** an agent-initiated payment with a fee of 2.50 EGP reaches Completed, **When** the system finalizes the payment, **Then** a commission of 1.00 EGP is recorded as a ledger entry for the agent. **Given** a payment fails or is refunded, **When** the payment reaches its final state, **Then** no commission is recorded. **Given** an admin changes fee values or promo dates in configuration, **when** the next payment is initiated, **Then** the new values apply without a code change or redeployment. Given a TopUpNet payment of 75.00 EGP, When the 1.5% fee (1.125 EGP) is calculated, Then it is rounded half-up to 1.13 EGP. Given an agent-initiated payment during an active promotion (fee \= 0.00 EGP) reaches Completed, When the system finalizes the payment, Then the agent earns 0.00 EGP commission and no positive commission ledger entry is created.  |

**Scenarios** 

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Customer or agent submits a bill payment with biller and amount | 2- System validates the amount (5 to 10,000 EGP) and identifies the biller |
| 3- (none) | 4- System loads the fee configuration and checks whether the biller is the promo biller and the current date is within the promo period |
| 5- (none)  | 6- If promo applies, fee \= 0\. Otherwise the biller's rule applies: fixed 2.50 (ElectroCo, AquaCo), 1.5% with 1 EGP minimum (TopUpNet), or tiered 2 / 4 (NetCo) |
| 7- Customer views the fee summary and confirms | 8- System stores the fee on the payment and records an ACTIVE hold for (bill \+ fee) in PAYMENT\_HOLD, reducing the computed available balance. |
| 9- (none) | 10- When the payment reaches Completed, the hold in PAYMENT\_HOLD is captured (CAPTURED) and settled debit entries (Bill Payment and Service Fee) are appended to LEDGER\_ENTRY. |
| 11- (none) | 12- If the payment was initiated via an agent's POS terminal, system appends a Credit commission ledger entry \= 40% of the fee (HALF\_UP) to that POS terminal's ledger. |
| 13- Admin updates fee values or promo dates in configuration | 14- System validates and saves them, and applies them to subsequent payments only |

**Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Fee configuration is missing or invalid for the biller | 2- System rejects the payment before holding funds, returns a clear error, and logs it for operations |
| 3- Admin sets promo end date before start date | 4- System rejects the configuration with a validation error and keeps the previous values |
| 5- Admin configures a promo for an unknown biller, or for more than one biller at the same time | 6- System rejects the configuration (only one promo biller is allowed) |
| 7- Payment amount is outside 5 to 10,000 EGP | 8- System rejects the request before any fee calculation or hold |
| 9- Available balance is less than bill \+ fee | 10- System rejects the payment with "insufficient balance" and creates no hold or ledger entry |
| 11- Fee config changes while a payment is in progress | 12- System uses the fee already stored on that payment, so it is not recalculated |
| 13- Payment ends Failed, Refunded, or Unknown | 14- System creates no commission. Only Completed payments earn it, and an Unknown payment earns it only once later confirmed as Completed |
| 15- Duplicate request with the same idempotency key | 16- System returns the original result and does not recalculate or create a second fee or commission |
| 17- Customer (non-agent) pays directly through the app | 18- System charges the fee but creates no agent commission |

**User Story \#17**

| User Story ID | US \#17 |
| :---- | :---- |
| **User Story Name**  | Agent Bill Payment on Behalf of Customer and Commission |
| **Priority** | Should |
| **Actors** | Primary Actor: Shop Agent Secondary Actors: Walk-in Customer (pays cash, needs no PayLink account, receives notifications by phone number), External Billers (ElectroCo, AquaCo, TopUpNet, NetCo)  |
| **Description** | As a shop agent, I want to pay a utility bill on behalf of a walk-in customer using my POS terminal's available float and receive 40% of the service fee as commission when the payment completes, so that I can serve cash customers, be rewarded fairly, and have every movement recorded accurately, exactly once, and traceably. |
| **Pre condition** | The shop agent is authenticated on an active PayLink POS terminal. The walk-in customer has handed the agent physical cash for the bill amount plus the service fee out-of-band. The agent enters a valid 11-digit customer mobile number for notifications. The agent's POS terminal has a ledger-computed available balance of at least (bill amount \+ fee), and the payment passes the fraud, limit, and velocity checks. The service fee has been calculated (FR-16) and stored on the payment record, and the 40% commission rate is stored in configuration.  |
| **Post condition** | The payment is processed through its lifecycle: an ACTIVE hold for (bill amount \+ fee) is recorded in PAYMENT\_HOLD against the agent's POS terminal float, then captured (CAPTURED) with settled debit entries appended to LEDGER\_ENTRY upon Completed. Upon Completed, a commission of 40% of the stored service fee (exact Decimal, 2 decimal places, rounded HALF\_UP) is credited to the agent's POS terminal via an immutable append-only Credit ledger entry (entry\_type \= 'Agent Commission') in the same atomic transaction as the transition to Completed. The commission is credited strictly once per payment, and every debit and commission credit is written to the append-only audit log (FR-25). If the fee is 0.00 EGP (active promotion), the commission is 0.00 EGP and no commission ledger entry is created. No commission is credited in Initiated, FundsHeld, SentToBiller, Unknown, Failed, Rejected, or Refunded; an Unknown payment later confirmed Completed earns its commission at that moment. The customer's mobile number receives an SMS (and push notification, if registered) on completion or failure (FR-22). |
| **Acceptance Criteria** | **Given** an agent-initiated ElectroCo or AquaCo payment with a fee of 2.50 EGP, **When** it reaches `Completed`, **Then** 1.00 EGP is credited to the agent's POS terminal as a ledger entry. **Given** an agent-initiated TopUpNet payment of 300 EGP (fee 4.50 EGP), **When** it reaches `Completed`, **Then** a commission of 1.80 EGP is credited. **Given** an agent-initiated NetCo payment above 200 EGP (fee 4 EGP), **When** it reaches `Completed`, **Then** a commission of 1.60 EGP is credited. **Given** a stored fee of 1.51 EGP, **When** the commission is calculated, **Then** it is 0.60 EGP (0.604 rounded half-up). **Given** a payment in `Initiated`, `FundsHeld`, `SentToBiller`, or `Unknown`, **When** the agent views their POS terminal, **Then** no commission has been credited. **Given** a payment ends in `Failed`, `Rejected`, or `Refunded`, **When** the final state is reached, **Then** no commission is credited, and any held amount is released back to the agent's available balance (`Rejected` never held funds). **Given** a payment in `Unknown`, **When** a retry, callback, or reconciliation confirms it `Completed`, **Then** the commission is credited at that moment. **Given** an active promotion makes the fee 0.00 EGP, **When** the payment completes, **Then** the commission is 0.00 EGP. **Given** a request is repeated with the same idempotency key, **When** the system receives it, **Then** it returns the original result and credits no additional commission. **Given** a TopUpNet callback is received more than once, **When** the duplicate arrives, **Then** it is ignored and the commission is not credited again. **Given** a commission is credited, **When** the ledger is queried, **Then** the entry is append-only, linked to the payment ID and agent, and present in the audit log. **Given** a payment reaches `Completed` or `Failed`, **When** the final state is reached, **Then** an SMS is sent to the customer's phone number (and push if registered), and a failed notification is retried 3 times and then marked undelivered without affecting the payment or commission. **Given** an admin changes the commission rate in configuration, **When** the next payment completes, **Then** the new rate applies without a code change, and completed payments are unaffected. |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Walk-in customer gives the agent cash for the bill amount plus the fee | 2- (none, handled outside the system) |
| 3- Agent selects the biller, enters the bill details, amount, and the customer's phone number on the terminal, and submits with an idempotency key | 4- System validates the amount (5 to 10,000 EGP) and phone number, runs fraud, limit, and velocity checks, and calculates the fee (FR-16) |
| 5- (none) | 6- System records an ACTIVE hold for (bill \+ fee) in PAYMENT\_HOLD—reducing the POS terminal's computed available balance (Initiated \-\> FundsHeld)—and sends the payment request to the biller (SentToBiller). |
| 7- (none) | 8- Biller confirms. The payment moves to `Completed` and the hold becomes a final charge |
| 9- (none) | 10- In the same atomic transaction, system captures the hold, posts settled debit entries, computes commission \= 40% of the stored fee (HALF\_UP, 2 decimals), appends a Credit ledger entry to the POS terminal's ledger, and writes the audit log. |
| 11- Agent views POS terminal balance and transaction history. | 12- System shows the payment debit and the separate commission credit |
| 13- Agent hands the customer the receipt | 14- System sends an SMS to the customer's phone number confirming the completed payment (and push, if the number belongs to a registered PayLink user) |


  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Agent submits without a valid customer phone number | 2- System rejects the request with a validation error before any hold is created |
| 3- Agent submits a payment but the available balance is below bill \+ fee | 4- System rejects it with "insufficient balance". No hold, ledger entry, or commission is created |
| 5- Two concurrent payments from the same agent's POS terminal would together exceed the available balance | 6- System serializes the balance check so the balance never goes negative. The second request is rejected with no commission |
| 7- Fraud, limit, or velocity check fails before funds are held | 8- Payment is `Rejected`, no funds move, and no commission is credited |
| 9- Biller refuses the payment | 10- Payment moves `Failed` → `Refunded`, the hold is released to the agent, no commission is credited, and a failure SMS is sent to the customer's phone number. The agent returns the cash outside the system |
| 11- Biller does not respond within 10 seconds | 12- Payment moves to `Unknown` and is never auto-refunded or credited. Retries run after 1, 5, and 15 minutes, with nightly reconciliation as a last check |
| 13- An `Unknown` payment is later confirmed `Completed` | 14- System credits the commission once at that moment and sends the completion SMS to the customer |
| 15- An `Unknown` payment is later confirmed as never received by the biller | 16- System refunds the hold, credits no commission, and sends a failure SMS to the customer |
| 17- Duplicate payment request with the same idempotency key | 18- System returns the original result and creates no second debit, hold, or commission |
| 19- Duplicate TopUpNet callback arrives | 20- System ignores it. A uniqueness check on the payment's commission entry prevents a second credit |
| 21- A callback and a reconciliation run both try to complete the same `Unknown` payment at once | 22- System locks the payment record, so only one transition to `Completed` wins and exactly one commission is credited |
| 23- The commission credit fails (database or ledger error) | 24- The whole completion transaction rolls back and is retried, so a payment is never `Completed` without its commission entry |
| 25- The agent's account is blocked (for example by the velocity rule) when the payment completes | 26- Commission is still credited as a ledger entry, because earned commission is never dropped |
| 27- SMS or push delivery to the customer fails | 28- System retries 3 times, then marks the notification undelivered. The payment status and commission are unaffected |
| 29- Customer pays through the mobile app rather than an agent terminal | 30- Fee is charged to the customer's own wallet and no commission is created |
| 31- Admin sets the commission rate to an invalid value (negative, or above 100%) | 32- System rejects the configuration and keeps the previous value |

* **User Story \#18**

| User Story ID | US \#18 |
| :---- | :---- |
| **User Story Name**  | Payments Above the Single-Payment or Daily Limit Are Rejected with a Clear Reason |
| **Priority** | Must |
| **Actors** | Registered Customer, Shop Agent |
| **Description** | As a Customer or Shop Agent, I want payments above the single-payment limit or my daily limit to be rejected with a clear reason, so that I know exactly which limit was exceeded and can adjust the amount or try again later. |
| **Pre condition** | The payment request has been received with an idempotency key. Limits are stored in configuration: single payment 5.00 to 10,000.00 EGP, daily utility bill payment limit of 5,000.00 EGP (Basic customer wallet) and 30,000.00 EGP (Verified customer wallet or agent POS terminal), resetting at 00:00 EET. The paying wallet tier or POS terminal limit is known. |
| **Post condition** | Limits are checked with exact `Decimal` math on the bill amount, before any funds are held. If a limit is violated, the payment moves `Initiated` → `Rejected` (terminal state), no funds are held or moved, and the payment is saved with its idempotency key and audit-logged. The response contains a reason code (`BELOW_MIN_AMOUNT`, `SINGLE_LIMIT_EXCEEDED`, or `DAILY_LIMIT_EXCEEDED`), a message, and the relevant numbers (limit, requested amount, and for the daily limit also the amount used and the remaining allowance). If all limits pass, the payment continues to the fraud and velocity checks. |
| **Acceptance Criteria** | **Given** a payment of less than 5 EGP, **When** limits are checked, **Then** it is `Rejected` with `BELOW_MIN_AMOUNT`. **Given** a payment above 10,000 EGP, **When** limits are checked, **Then** it is `Rejected` with `SINGLE_LIMIT_EXCEEDED`. **Given** a basic account that has used 4,800 EGP today (Completed and in-flight payments, Cairo time), **When** it submits a 300 EGP payment, **Then** it is `Rejected` with `DAILY_LIMIT_EXCEEDED`, showing 200 EGP remaining. **Given** a verified account or a shop agent that has used 29,800 EGP today, **When** it submits a 500 EGP payment, **Then** it is `Rejected` with `DAILY_LIMIT_EXCEEDED` (30,000 EGP limit), showing 200 EGP remaining. **Given** a payment of exactly 10,000 EGP, or one that brings the daily total to exactly the limit, **When** limits are checked, **Then** it is accepted (limits are inclusive). **Given** a payment is `Rejected`, **When** the request is repeated with the same idempotency key, **Then** the same rejection is returned. **Given** an admin changes a limit in configuration, **When** the next payment is made, **Then** the new value applies without redeployment. |

**Scenarios** 

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Customer or agent submits a payment with biller, amount, and idempotency key | 2- System creates the payment as `Initiated` and loads the account's tier and the configured limits |
| 3- (none) | 4- System checks the single-payment limit, then the daily limit (today's Completed and in-flight total \+ this amount), using exact `Decimal` math |
| 5- (none) | 6- Both pass, so the payment continues to the fraud and velocity checks and then the fund hold |

**Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Amount is below 5 or above 10,000 EGP | 2- System moves the payment to `Rejected`, holds no funds, and returns `BELOW_MIN_AMOUNT` or `SINGLE_LIMIT_EXCEEDED` with the limit and amount |
| 3- Amount would push the daily total above the account's daily limit | 4- System moves the payment to `Rejected`, holds no funds, and returns `DAILY_LIMIT_EXCEEDED` with the limit, used amount, and remaining allowance |
| 5- Two concurrent payments from the same account would together exceed the daily limit | 6- System runs the daily limit check and PAYMENT\_HOLD creation under an atomic per-wallet or per-terminal lock, so the second concurrent payment is rejected. |
| 7- Duplicate request with the same idempotency key | 8- System returns the original result without re-evaluating |
| 9- Limit configuration is missing or invalid | 10- System rejects the payment and logs an error, rather than falling back to a hardcoded limit |

* **User Story \#19**

| User Story ID | US \#19 |
| :---- | :---- |
| **User Story Name**  | More Than 5 Payments in 60 Seconds Blocks the Account for 10 Minutes |
| **Priority** | Should |
| **Actors** | Registered Customer, Shop Agent |
| **Description** | As a Customer or Shop Agent, I want my account to be temporarily blocked when too many payment attempts are made in a short time, so that my wallet is protected from fraud, runaway scripts, and accidental repeated submissions. |
| **Pre-condition** | The payment request has been received with an idempotency key. Velocity values are stored in configuration: max attempts \= 5, window \= 60 seconds, block duration \= 10 minutes. The paying account is identified (the customer's account, or the agent's account for terminal payments).  |
| **Post condition** | Every new idempotency key counts as one attempt when the request is received, whatever its outcome, using a sliding 60-second window per paying user account across all channels. On the 6th attempt within 60 seconds, the payment moves Initiated \-\> Rejected (no PAYMENT\_HOLD created), the user account receives a persistent 10-minute velocity block (velocity\_blocked\_until \= now \+ 10 minutes, independent of any MANUAL block), and the block is written to the audit log. The response returns VELOCITY\_LIMIT\_EXCEEDED with the block expiry time and seconds remaining. While blocked, new attempts are rejected immediately with ACCOUNT\_TEMPORARILY\_BLOCKED (and expiry details), saved as Rejected with their idempotency key, and neither counted nor extending the block. Once velocity\_blocked\_until elapses, the block lifts automatically with an audit entry and the attempt counter restarts. Only new payment initiation is blocked; in-flight payments (FundsHeld, SentToBiller, Unknown) continue and settle normally, and the user can still view balances and history. |
| **Acceptance Criteria** | **Given an account has made 5 payment attempts within 60 seconds, When it submits a 6th new attempt, Then the payment is `Rejected` with `VELOCITY_LIMIT_EXCEEDED`, no funds are held, the account is blocked for 10 minutes, and the block is audit-logged. Given an account has made 4 attempts within 60 seconds, When it submits a 5th, Then the attempt is processed normally and no block is applied. Given an account is blocked, When it submits a new payment, Then it is rejected immediately with `ACCOUNT_TEMPORARILY_BLOCKED` showing the expiry time and seconds remaining, and the block is not extended. Given an account is blocked, When a request repeats an earlier idempotency key, Then the original result is returned and it is not counted as a new attempt. Given an account is blocked and has an `Unknown` payment, When it is later confirmed `Completed`, Then it settles and any commission is credited normally. Given the 10-minute block has elapsed, When the account submits a new payment, Then it is accepted for processing, the counter has restarted, and the block lift is audit-logged. Given the 6th attempt would also exceed an FR-18 limit, When it is evaluated, Then the velocity rejection is returned and the block still starts. Given an admin changes the attempts, window, or block duration in configuration, When the next attempt arrives, Then the new values apply without redeployment, and an active block keeps its original expiry.** |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Customer or agent submits a payment with biller, amount, and idempotency key | 2- System checks for a duplicate idempotency key, then counts the attempt for the paying account in the sliding 60-second window |
| 3- (none) | 4- Count is 5 or fewer, so the payment continues to the FR-18 limit checks, the fraud checks, and the fund hold |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Account submits its 6th attempt within 60 seconds | 2- System moves the payment to `Rejected`, holds no funds, blocks the account for 10 minutes, writes the audit log, and returns `VELOCITY_LIMIT_EXCEEDED` with expiry details |
| 3- Blocked account submits a new payment | 4- System rejects it immediately with `ACCOUNT_TEMPORARILY_BLOCKED`, without counting it or extending the block |
| 5- Duplicate request with an already-used idempotency key (blocked or not) | 6- System returns the original result and does not count it as a new attempt |
| 7- Several requests from the same account arrive at the same time | 8- System updates the attempt counter atomically, so exactly the 6th and later requests are rejected |
| 9- An `Unknown` or other in-flight payment settles while the account is blocked | 10- System completes, refunds, or credits it normally, because the block affects only new payments |
| 11- Velocity configuration is missing or invalid | 12- System rejects the payment and logs an error, rather than falling back to hardcoded values |

* **User Story \#20**

| User Story ID | US \#20 |
| :---- | :---- |
| **User Story Name**  | Support Employee Searches a Payment by Reference and Sees Its Full History |
| **Priority** | Must |
| **Actors** | Support Employee |
| **Description** | As a Support Employee, I want to search for a payment by its PayLink payment reference and see its full history, so that I can quickly investigate customer and agent complaints and explain exactly what happened to the money. |
| **Pre-condition** | The support employee is authenticated and has the Support role. The employee enters a PayLink payment reference (exact match, trimmed, case-insensitive). |
| **Post condition** | The system shows a summary header with the following fields. Phone numbers are masked. reference biller bill amount, fee, and total current state (with an "as of" timestamp) initiator creation time external biller reference (when returned by the biller, otherwise "Not available") \- For agent-initiated payments: the Agent ID, POS Terminal ID, and the commission amount credited to the POS terminal ledger ("Not credited" if the payment is not Completed). \- Hold and Ledger records: the associated PAYMENT\_HOLD status (ACTIVE, CAPTURED, or RELEASED) and all linked append-only LEDGER\_ENTRY records (entry ID, entry type, debit or credit direction, exact 2-decimal EGP amount, target wallet ID or POS terminal ID, and timestamp). The timeline of state transitions (`Initiated` → `FundsHeld` → `SentToBiller` → `Completed` / `Failed` / `Unknown` / `Rejected` / `Refunded`) is shown in chronological order. Each entry has a timestamp (Cairo time), a trigger (customer app, agent terminal, biller response or callback, retry scheduler, reconciliation, system), and the rejection or failure reason where applicable. Retry attempts are shown for `Unknown` payments (after 1, 5, and 15 minutes, and nightly reconciliation) with time and outcome. Ignored duplicate callbacks appear as informational events. All linked append-only ledger entries are shown (entry ID, type, debit or credit, exact amount, wallet, timestamp). The notification history shows each SMS and push delivery attempt with channel, timestamp, attempt number (initial attempt plus up to 3 retries), and final status (`Delivered` or `Undelivered`). A reference that does not exist returns `PAYMENT_NOT_FOUND`, and a badly formatted one returns `INVALID_REFERENCE`. The screen is read-only, and every search (found or not) is audit-logged with employee ID, reference, result, and timestamp. |
| **Acceptance Criteria** | **Given a `Completed` agent-initiated payment, When support searches its reference, Then the header shows the biller reference, Agent ID, and commission amount, followed by the full timeline, ledger entries, and notification history. Given a `Rejected` payment (FR-18 or FR-19), When support searches its reference, Then the timeline shows `Initiated` → `Rejected` with the reason code and message, and no hold entries. Given an `Unknown` payment, When support searches its reference, Then each retry (1, 5, and 15 minutes) and reconciliation check is shown with its time and outcome. Given an SMS that failed twice and then succeeded, When support views the notification history, Then 3 attempts with timestamps are shown and the final status is `Delivered`. Given a notification that failed all attempts including 3 retries, When support views the history, Then the final status is `Undelivered`. Given the biller has not returned a reference, When support views the header, Then the biller reference shows "Not available". Given a reference that does not exist, When support searches it, Then `PAYMENT_NOT_FOUND` is returned with the reference searched. Given a user without the Support role, When they try to search, Then access is denied with a 403\.** |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Support employee enters a payment reference and searches | 2- System verifies the Support role, validates the reference format, and looks up the payment |
| 3- (none) | 4- System returns the summary header (including biller reference and, for agent payments, Agent ID and commission) |
| 5- (none) | 6- System returns the chronological timeline, retry attempts, and linked ledger entries |
| 7- Support employee scrolls to the notification history | 8- System shows each SMS and push attempt with channel, timestamp, attempt number, and final status |
| 9- (none) | 10- System writes an audit log entry for the search |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Reference does not exist | 2- System returns `PAYMENT_NOT_FOUND` with the searched reference and audit-logs the search |
| 3- Reference is badly formatted or empty | 4- System returns `INVALID_REFERENCE` and does not query the database |
| 5- User without the Support role attempts a search | 6- System denies access (403) and audit-logs the attempt |
| 7- Payment is still in progress | 8- System shows its current state with an "as of" timestamp, and support refreshes to see changes |
| 9- Payment was not initiated by an agent | 10- System omits the Agent ID and commission fields from the header |
| 11- No notification was sent (for example, a `Rejected` payment) | 12- System shows an empty notification history instead of an error |

* **User Story \#21**

| User Story ID | US \#21 |
| :---- | :---- |
| **User Story Name**  | Support Employee Blocks and Unblocks an Account |
| **Priority** | Should |
| **Actors** | Support Employee, Registered Customer or Shop Agent (target user account) |
| **Description** | As a Support Employee, I want to block and unblock customer and agent accounts with a recorded reason, so that I can stop suspected fraud or misuse quickly and restore access once the issue is resolved. |
| **Pre-condition** | The support employee is authenticated and has the Support role. The target is an existing customer or agent account, identified by account ID. A reason (free text, trimmed, 10 to 500 characters) is provided for both blocking and unblocking. |
| **Post condition** | **Block: a persistent MANUAL block with no expiry (is\_manually\_blocked \= TRUE on USER) is applied. It is independent of any FR-19 VELOCITY block (velocity\_blocked\_until), so if a velocity block is active, the manual block remains in effect after velocity\_blocked\_until expires. Unblock: both active block flags (is\_manually\_blocked \= FALSE and velocity\_blocked\_until \= NULL) are cleared, the FR-19 attempt counter is reset, and the account becomes Active immediately.** Every successful block or unblock is written to the append-only Audit Log (FR-25) with employee ID, target account ID, action, reason, and timestamp, in the same transaction as the status change. If the audit write fails, the change is rolled back. Denied or failed attempts are also audit-logged with their outcome. While blocked, a new payment attempt moves `Initiated` → `Rejected` with `ACCOUNT_BLOCKED` and a generic "contact support" message (the support reason and any expiry are not disclosed). No funds are held, the attempt is not counted toward FR-19, and a duplicate idempotency key returns the original result. In-flight payments (`FundsHeld`, `SentToBiller`, `Unknown`) still settle, refund, and credit agent commission normally. The user can still log in and view their balance and history. No SMS or push is sent for blocking or unblocking. |
| **Acceptance Criteria** | **Given an Active account, When a support employee blocks it with a valid reason, Then the account is blocked, and the audit log records employee ID, account ID, `BLOCK`, reason, and timestamp. Given a missing or too-short reason, When a support employee blocks or unblocks an account, Then a validation error is returned and nothing changes. Given a blocked account, When it submits a new payment, Then the payment is `Rejected` with `ACCOUNT_BLOCKED` and no funds are held. Given a blocked account with an `Unknown` payment, When the payment is later confirmed `Completed`, Then it settles normally and any agent commission is credited. Given an account that has only an active `VELOCITY` block, When a support employee blocks it, Then a `MANUAL` block is applied on top, and the account remains blocked after the 10-minute velocity block expires. Given an account that already has an active `MANUAL` block, When a support employee blocks it again, Then 409 `ALREADY_BLOCKED` is returned and no new block is recorded. Given a manually blocked account, When a support employee unblocks it with a valid reason, Then the account is Active immediately and can submit payments. Given an account that has only an active `VELOCITY` block, When a support employee unblocks it, Then the velocity block is lifted early and the attempt counter is reset. Given an account with no active block, When a support employee unblocks it, Then 409 `ALREADY_ACTIVE` is returned. Given a caller without the Support role, When they try to block or unblock, Then 403 Forbidden is returned.** |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Support employee selects an account and chooses Block, entering a reason | 2- System verifies the Support role, validates the target (customer or agent) and the reason |
| 3- (none) | 4- System applies a `MANUAL` block and writes the audit entry in the same transaction |
| 5- (none) | 6- From now on, new payment attempts from the account are rejected with `ACCOUNT_BLOCKED`, while in-flight payments settle normally |
| 7- Support employee later chooses Unblock, entering a reason | 8- System clears all active blocks (`MANUAL` and `VELOCITY`), resets the velocity counter, sets the account to Active, and writes the audit entry |

  **Exceptional Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Caller without the Support role attempts to block or unblock | 2- System returns 403 Forbidden and audit-logs the attempt |
| 3- Reason is missing or outside 10 to 500 characters | 4- System returns a validation error and changes nothing |
| 5- Account ID does not exist | 6- System returns 404 `ACCOUNT_NOT_FOUND` and audit-logs the failed attempt |
| 7- Target is a support or admin account | 8- System returns `TARGET_NOT_ALLOWED` and changes nothing |
| 9- Block is requested on an account with an active `MANUAL` block | 10- System returns 409 `ALREADY_BLOCKED` with no new block entry |
| 11- Unblock is requested on an account with no active block | 12- System returns 409 `ALREADY_ACTIVE` |
| 13- Two support employees act on the same account at the same time | 14- System serializes the requests, and the second gets 409 if the state already matches |
| 15- A payment arrives at the same moment as the block | 16- System checks user block status under the atomic per-wallet or per-terminal lock: a payment that passed before the block is in-flight and settles normally, whereas any new payment attempt is rejected with ACCOUNT\_BLOCKED without creating a PAYMENT\_HOLD. |
| 17- Audit log write fails | 18- System rolls back the status change and returns an error |

**User Story \#22**

| User Story ID | US \#22 |
| :---- | :---- |
| **User Story Name**  | Customer SMS and Push Notifications on Payment Completion and Failure  |
| **Priority** | Must |
| **Actors** | **Primary Actor: Registered Customer (or Walk-in Customer SMS Recipient) Secondary Actor: External SMS & Push Notification Gateway**  |
| **Description** | **As a** registered PayLink customer, **I want** to automatically receive both an SMS and a push notification whenever my bill payment reaches a terminal **Completed** or **Failed** state, **So that** I am immediately informed of the final payment outcome, transaction reference, and exact amount deducted or released without needing to manually refresh the application. |
| **Pre condition** | \- A bill payment initiated by (or on behalf of) a registered customer transitions to a terminal **Completed** or **Failed** state in the payment lifecycle (per **FR-11** and **FR-13**). \- The target customer profile has a valid registered 11-digit Egyptian mobile number (from registration under **US-01**) for SMS delivery and/or an active registered device push token. \- PayLink Notification Service is operational. |
| **Post condition** | **On Payment Completion :** \- The system dispatches both an SMS (to the customer's registered 11-digit Egyptian mobile number) and a Push Notification containing: payment reference ID, biller name, principal amount, service fee, total amount charged (in exact 2-decimal EGP format), status (Completed), and EET timestamp. \- Delivery statuses for both channels (SMS and Push) are recorded independently. **On Payment Failure (Failed \-\> Refunded): Once the payment transitions to Failed and its ACTIVE hold in PAYMENT\_HOLD is released (RELEASED) back to the customer's EGP wallet or agent's POS terminal available balance (Refunded), the system dispatches an SMS (and a Push Notification if the recipient is a registered user with an active device token) containing: payment reference ID, biller name, attempted total amount (in exact 2-decimal EGP format), status (Failed), a clear failure reason, and confirmation that held funds have been released back to the available balance. Delivery statuses for both channels (SMS and Push) are recorded independently.** **On Channel Delivery Failure:** \- Notification delivery failure does **not** roll back or alter the terminal payment state (Completed or Refunded) or ledger entries; failed notifications are handed off to the retry mechanism (up to 3 retries before being marked Undelivered per **FR-23**). |
| **Acceptance Criteria** | **AC-1: Dual-Channel Notification on Payment Completion** \- **Given** a customer's bill payment transitions to the terminal Completed state, \- **When** the payment finalization event is processed, \- **Then** the system sends both an SMS and a push notification to the customer containing the payment reference ID, biller name, exact EGP total charged, and completion status**. AC-2: Dual-Channel Notification on Payment Failure and Hold Release (FR-22 & FR-12)** \- **Given** a customer's bill payment transitions to Failed (via immediate biller rejection, exhausted Unknown retries at 1/5/15 minutes, or nightly reconciliation mismatch) and its hold is released to Refunded, \- **When** the failure/refund event is processed, \- **Then** the system sends both an SMS and a push notification informing the customer of the failure with a clear reason and confirming that held funds were released back to their available balance. |

**Scenarios** 

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- A customer's bill payment reaches Completed (or transitions to Failed and releases its hold to Refunded).  |  |
|  | 2- The Payment Lifecycle service emits a payment outcome event containing the payment reference ID, customer ID, biller name, exact 2-decimal EGP amounts, outcome status, failure reason (if failed), and EET timestamp  |
|  | 3- The Notification Engine resolves the customer's registered 11-digit Egyptian mobile number and active push device token(s), formats the outcome message, and dispatches both an SMS and a Push Notification asynchronously  |
|  | 4- The external SMS and Push gateways confirm acceptance, and the system records both notifications as `Delivered`  |
| 5- The customer receives both the SMS and the push message confirming the final payment result.  |  |

**Exceptional Scenario** 

**E-1: One or Both Notification Channels Fail to Deliver** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- A payment reaches Completed (or Failed / Refunded), and the Notification Engine dispatches the SMS and push message, but the SMS gateway (or push service) rejects or times out.  |  |
|  | 2- The system isolates the notification failure so the settled payment (`Completed` or `Refunded`) and ledger entries remain unaffected.  |
|  | 3- The system queues the failed channel message for up to 3 retry attempts before marking it `Undelivered` (per **FR-23**), while delivering the unaffected channel normally.  |

**User Story \#23**

| User Story ID | US \#23 |
| :---- | :---- |
| **User Story Name**  | Notification Delivery Retry Policy  |
| **Priority** | Should |
| **Actors** | **Primary Actor: Registered Customer (or Walk-in Customer SMS Recipient) Secondary Actor: External SMS, Email, and Push Notification Gateways**  |
| **Description** | **As** a PayLink platform, I want to automatically retry any failed notification (SMS, email, or push) up to 3 times before marking it as Undelivered,  **So** that transient external gateway outages do not cause missed customer alerts while preventing infinite retry loops and isolating payment settlement from notification failures. |
| **Pre condition** | \- A notification dispatch (triggered under US-22 or system events) failed on its initial delivery attempt due to a gateway error or timeout. \- The notification record currently has a retry count of 0 and is not yet in a terminal Delivered or Undelivered state. \- PayLink Notification Service and Retry Worker are operational. |
| **Post condition** | **On Retry Success (Within 3 Attempts):** \- The notification is successfully accepted by the external gateway on retry attempt 1, 2, or 3\. \- The notification status transitions to Delivered with the final attempt count and EET timestamp recorded. \- No further retry attempts are scheduled for that notification.  **On Exhaustion of All 3 Retries:**  \- After 3 consecutive failed retry attempts (4 total attempts including initial send), the notification status transitions to a terminal Undelivered state with the last gateway failure reason recorded. \- No further retry attempts are scheduled. \- \- The underlying settled payment (Completed or Refunded) and wallet or POS terminal ledger entries remain completely unaffected.  |
| **Acceptance Criteria** | **AC-1: Successful Delivery Within 3 Retries (FR-23) \- Given** a notification fails its initial delivery attempt, **\- When** the Notification Engine retries sending it and the external gateway succeeds on retry attempt 1, 2, or 3, **\- Then** the system marks the notification as Delivered and stops further retries.  **AC-2: Terminal Undelivered Status After 3 Failed Retries (FR-23 & Hard Case \#5) \- Given** a notification fails its initial delivery attempt and continues to fail across all 3 retry attempts, **\- When** the 3rd retry attempt fails, **\- Then** the system marks the notification as Undelivered, stops scheduling retries, and keeps the associated payment and wallet ledger state unchanged.  |

**Scenarios** 

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- A notification (SMS, email, or push) fails its initial send attempt due to a transient gateway timeout or error.  |  |
|  | 2- The Notification Engine records the failure, increments the retry counter, and schedules a retry attempt.  |
|  | 3- The Retry Worker re-dispatches the notification to the external gateway (within the maximum limit of 3 retries).  |
|  | 4- The external gateway accepts the message on retry attempt 1, 2, or 3, and the system updates the notification status to Delivered.  |
| 5- The customer receives both the SMS and the push message confirming the final payment result.  |  |

**Exceptional Scenario** 

**E-1: All 3 Retry Attempts Fail** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- A notification fails its initial send attempt while the external SMS, email, or push gateway experiences a prolonged outage.  |  |
|  | 2- The Retry Worker executes retry attempt 1, retry attempt 2, and retry attempt 3, all of which fail.  |
|  | 3- Upon the 3rd retry failure, the system transitions the notification status to Undelivered, records the final failure reason, halts further retries, and leaves the associated payment outcome untouched.  |

**User Story \#24**

| User Story ID | US \#24 |
| :---- | :---- |
| **User Story Name**  | Dynamic Configuration of Fees, Promotions, and Payment Limits  |
| **Priority** | Should |
| **Actors** | **PayLink Administrator** |
| **Description** | **As a** PayLink administrator, I want to update service fee rules (fixed, percentage, minimum, tiered), promotional biller period settings, and daily/single payment limits at runtime without code changes or application redeployment, **So** that business rules can adapt immediately to operational or marketing needs while preserving consistency for in-progress payments and logging every change |
| **Pre condition** | \- The requester holds an active, valid authenticated session with explicit Administrator privileges. \- PayLink Dynamic Configuration, Fee Engine, Fraud Checks, and append-only Audit Logging services (per FR-25) are operational |
| **Post condition** | **On Success:** \- The updated fee values, promotional configuration, or limit values (for Basic/Verified customer wallets and agent POS terminals) are persisted in runtime configuration. \- All newly initiated bill inquiries and payments immediately use the updated configuration values without restarting or redeploying the application. \- Any payment already in progress (FundsHeld, SentToBiller, or Unknown) retains the fee and limit snapshot captured at its initiation and is not retroactively recalculated. \- An immutable record capturing the configuration change (administrator actor ID, changed keys, old values, new values, and EET timestamp) is written to the append-only audit log (per FR-25). **On Failure:** \- Invalid configuration values are rejected, existing active configuration values remain intact, and no unlogged mutation occurs |
| **Acceptance Criteria** | **AC-1: Runtime Update of Fees, Limits, and Promo Period Without Redeployment  \- Given** an authenticated administrator submits valid updates to biller fee rules, promotional biller dates, or daily/single payment limits, **\- When** the configuration update is saved,  **\- Then** the system applies the new values to all subsequent payments immediately without redeploying the service and records the change in the append-only audit log (per FR-25).  **AC-2: Isolation of In-Progress Payments from Mid-Flight Configuration Changes (US-16) \- Given** a payment is currently in progress (FundsHeld, SentToBiller, or Unknown) with a previously calculated fee, **\- When** an administrator updates the fee or limit configuration, **\- Then** the in-progress payment completes or settles using its originally stored fee snapshot without recalculation |

* **Scenarios** 

  **Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The authenticated administrator navigates to the system configuration panel and submits updated fee rules or payment limits  |  |
|  | 2- The system verifies the administrator's role authorization and validates all submitted values  |
|  | 3- Within an atomic operation, the system persists the new runtime configuration values, invalidates/refreshes any cached configuration, and writes the before-and-after values along with the administrator actor ID and EET timestamp to the append-only audit log (per FR-25)  |
|  | 4- The system confirms the update to the administrator, and all subsequent inquiries and payments immediately apply the new rules without redeployment  |

  **Exceptional Scenario** 

  **E-1: Invalid Configuration Values or Conflicting Promo Rules** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- The administrator submits negative fee/limit amounts, sets minimum limit greater than maximum limit, sets a promotional end date earlier than the start date, or attempts to assign more than one promo biller simultaneously  |  |
|  | 2- The system detects the business rule violation during configuration validation  |
|  | 3- The system rejects the update with a specific validation error, retains the previous valid configuration values, and writes no change to the audit log.  |

	

	**User Story \#25**

| User Story ID | US \#25 |
| :---- | :---- |
| **User Story Name**  | Immutable Audit Logging for Money Movements and Administrative Actions  |
| **Priority** | Must  |
| **Actors** | **Registered Customer, Shop Agent, PayLink Administrator, Support Employee** |
| **Description** | **As** the PayLink platform, I want to automatically record every money movement and every administrative or support action into an append-only audit log, **So** that 100% of financial and privileged state changes have a tamper-evident record capturing who performed the action, when it occurred, and why. |
| **Pre condition** | \- A money movement or a privileged administrative/support action is initiated within a transactional operation. \- PayLink Append-Only Audit Logging Service and primary database are operational. |
| **Post condition** | **On Success:** \- An immutable audit record is persisted in the append-only audit log within the same atomic database transaction as the triggering business action. \-The audit record captures: unique audit ID, actor ID and role (who), exact UTC timestamp displayed in EET (when), action type and documented reason/context (why), target entity reference ID, and exact before/after state or 2-decimal EGP monetary values. \- Existing audit log entries cannot be updated or deleted through any application interface or service operation **On Failure (Audit Write Failure):** \- If writing the audit log entry fails for any reason, the entire surrounding database transaction is rolled back so no unlogged money movement or administrative change is committed |
| **Acceptance Criteria** | **AC-1: Atomic Audit Record Creation for Money Movements and Admin Actions   Given** any money movement or administrative/support action executes, **\- When** the operation commits, **\- Then** an immutable audit log entry containing who (actor ID and role), when (EET timestamp), and why (action type, reason, and reference details) is persisted in the same transaction. **AC-2: Transaction Rollback on Audit Logging Failure  \- Given** a money movement or administrative action is ready to commit, **\- When** the Audit Logging Service fails to write the audit record, **\- Then** the system aborts and rolls back the entire transaction so no money movement or configuration change occurs without an audit record. |

**Scenarios** 

**Normal Scenario** 

|                       Actor Action | System Response |
| :---- | ----- |
| 1- A customer, agent, administrator, or support employee triggers a money movement or a privileged administrative action  |  |
|  | 2- The executing domain service validates the business rules and initiates an atomic database transaction.  |
|  | 3- Within the same transaction, the Audit Logging Service constructs an immutable audit entry containing the unique audit ID, actor ID and role (who), EET timestamp (when), action type, reference ID, documented reason (why), and exact monetary or state details.  |
|  | 4- Both the business state change and the append-only audit log record are committed atomically, ensuring 100% auditability  |

**Exceptional Scenario** 

**E-1: Audit Log Persistence Failure (Atomicity Rollback)**

|                       Actor Action | System Response |
| :---- | ----- |
| 1- A money movement or administrative action executes its business logic, and the system attempts to write the corresponding entry to the append-only audit log  |  |
|  | 2- The database or Audit Logging Service encounters a write failure while inserting the audit record.  |
|  | 3- The system immediately aborts and rolls back the entire database transaction, leaving wallet and POS terminal balances, ledger entries, and administrative configurations completely unchanged so no unlogged mutation exists. |

**E-2: Attempt to Modify or Delete Existing Audit Records**

|                       Actor Action | System Response |
| :---- | ----- |
| 1- Any user, administrator, or internal service attempts to update or delete a previously committed entry in the audit log.  |  |
|  | 2- The system enforces append-only immutability rules and rejects the modification or deletion request.  |
|  | 3- The original audit log entry remains intact and unaltered  |

**Non-Functional:**

**NFR ID: NFR-01**

**Quality Attribute:** Correctness (Concurrency, Idempotency & Ledger Balance Integrity)

**Requirement Statement:** The system shall enforce unique idempotency keys across all financial operations and duplicate asynchronous callbacks, and atomically serialize outgoing balance and hold evaluations per wallet so that concurrent requests or retried submissions never result in duplicate charges or drive a wallet's hold-adjusted available balance (Available Balance \= (Sum of Credit entries \- Sum of settled Debit entries) \- Active Held Balance) below 0.00 EGP.

**Measurable Target:**

* 0 duplicate settled ledger entries, duplicate payment holds, or duplicate biller charges across 100% of retried requests sharing an identical idempotency key and duplicate asynchronous callbacks—specifically, at least 10 rapid retries of the same payment request with an identical idempotency key (as well as duplicate async callbacks) must produce strictly 1 ledger debit and 1 biller charge, returning the original outcome for all 10 requests.  
* 0 instances of a wallet's hold-adjusted available balance falling below 0.00 EGP under parallel request execution—specifically, at least 20 simultaneous bill payment requests fired at the exact same moment from a single wallet funded for only 1 payment must result in strictly 1 success, 19 rejections, and a final balance greater than or equal to 0.00 EGP.  
* 0.00 EGP variance between expected exact 2-decimal ledger sums (using HALF\_UP rounding, with no floating-point representation) and dynamically computed wallet balances post-execution.  
* Verification Method:  
* Execute an automated concurrency and idempotency test suite in Phase 2 that:  
  1. Single-Wallet Contention Test: Fires at least 20 simultaneous utility bill payment requests at the exact same moment from a single customer wallet funded for only 1 payment, asserting that per-wallet serialization processes them sequentially to yield strictly 1 success, 19 rejections (leaving no partial holds or debits), and a final hold-adjusted available balance greater than or equal to 0.00 EGP.  
  2. Duplicate Request & Callback Idempotency Test: Fires at least 10 rapid retries of the same payment request carrying an identical idempotency key (as well as duplicate asynchronous biller callbacks), asserting that strictly 1 ledger debit and 1 biller charge are recorded and that all 10 requests receive the identical original outcome with 0.00 EGP balance drift.

**NFR ID: NFR-02**

**Quality Attribute:** Performance (Sustained Payment Throughput & End-to-End Latency)

**Requirement Statement:** The system shall sustain a continuous utility bill payment processing rate of at least 100 payment requests per second over a 1-minute (60-second) window across concurrent customer wallets against fast synchronous mock billers while maintaining bounded end-to-end API response latency on a standard single-instance reference deployment.

**Measurable Target:**

* Sustained processing throughput of at least 100 bill payments/second (6,000 total payment requests) maintained continuously for 1 minute (60 seconds), simulating 100 different customers paying utility bills simultaneously from a pool of at least 500 pre-funded customer wallets (rather than concentrating all 6,000 requests on a single wallet).  
* End-to-end API response time is maintained at p95 less than or equal to 500 ms and p99 less than or equal to 1,000 ms against fast synchronous mock billers (such as ElectroCo) configured with a 50–150 ms simulated response delay and a 100% success response rate.  
* 0% dropped requests or internal server errors and 0 ledger reconciliation discrepancies (0.00 EGP variance between the sum of settled ledger entries minus active holds and computed wallet balances) during or after the load run.  
* Measured on a standard single-instance reference deployment (1 application service instance and 1 relational database instance, provisioned with 2 CPU cores and 2 GB RAM for the application) to ensure consistent and reproducible benchmark results across test executions.  
* Verification Method:  
* Configure an automated load-generation harness in Phase 2 against the standard single-instance reference deployment (1 application service instance provisioned with 2 CPU cores and 2 GB RAM connected to 1 relational database instance) and fast synchronous mock billers (such as ElectroCo) configured with a 50–150 ms simulated response delay and a 100% success response rate.  
* Dispatch a constant arrival rate of 100 utility bill payment requests/second continuously for 1 minute (6,000 total requests) simulating 100 different customers drawing from a pool of at least 500 pre-funded customer wallets, verifying achieved throughput, p95 less than or equal to 500 ms and p99 less than or equal to 1,000 ms latency bounds, 0% internal server errors, and post-load ledger-to-balance reconciliation across all participating wallets.

**NFR ID NFR-03:**

**Quality Attribute Resilience (Fault Isolation & Graceful Degradation)**

**Target Statement:**

A single external biller outage, slow response, or timeout must not block, degrade, or halt bill inquiries or payments to other operational billers, and must never cause fund loss or premature refunds.

**Measurable Metrics:**

1\. Fault Isolation (0% Cross-Biller Impact): When one biller (e.g., ElectroCo) experiences a 100% failure rate or continuous timeouts (\> 10 seconds), payments to other healthy billers (e.g., AquaCo, TopUpNet) maintain a \>= 99% success rate.

2\. Strict Timeout Bound: Every synchronous call to a live external biller enforces a hard timeout of 10.0 seconds (within \+/- 500 ms tolerance), transitioning timed-out payments to Unknown rather than hanging threads.

3\. Fund Safety During Outage: 100% of timed-out payments remain in Unknown with funds preserved in Held Balance (0% premature refunds or negative balances) until resolved via the 3 scheduled retries (1, 5, and 15 minutes) or nightly reconciliation.

4\. Notification Gateway Isolation: A 100% outage of the external SMS/push provider results in 0% failed payment settlements; 100% of affected notifications are queued for up to 3 retries before being marked Undelivered.

**NFR ID NFR-04**

**Quality Attribute Modifiability (Extensibility & Change Isolation)**

| Target Statement | Adding a new external biller or migrating an existing biller's protocol/API version must be isolated strictly to the Biller Integration module and runtime configuration, without modifying core domain logic or other modules. |
| :---- | :---- |
| **Measurable Metrics** | 1\. New Biller Onboarding Isolation : Adding a new biller (such as NetCo batch or a 5th mock biller) requires changes to 0 files outside the Biller Integration adapter package, Biller Catalog/Fee configuration, and test suites (100% of core modules—Accounts & Wallet, Payment Processing, Fees & Commissions, Notifications, Fraud Checks—remain unmodified). 2\. Protocol & API Version Migration Isolation (Phase 2 Change Request): Upgrading an existing biller's integration contract (such as ElectroCo API v2 changing field names, switching amounts from EGP to piasters, and adding request signatures) requires modifying \<= 1 biller adapter class/component and its configuration, with 0 lines changed across all other modules. 3\. Runtime Business Rule Modification (FR-24): Updating fee formulas, promotional biller dates, or daily/single payment limits requires 0 code edits and 0 redeployments (100% applied via configuration updates) |

**NFR ID: NFR-05:**  
**Name**: Auditability of Money Movements  
**Category** : Auditability / Compliance  
**Priority** : Must  
**Requirement:** 100% of money movements must have an audit record that shows who performed the action, when it happened, and why.  
**Scope:** 100% of money movements across customer EGP wallets and agent POS terminals, including all PAYMENT\_HOLD lifecycle events (fund hold creation and hold release) and all append-only LEDGER\_ENTRY records (wallet top-up, bill payment debit, service fee revenue, agent commission credit, refund, and administrative reversal).

**Details:**

* **Who:** the actor ID (customer, agent, or support employee), or the named system component for automated actions (retry scheduler, reconciliation job, callback handler).  
* **When:** a UTC timestamp, displayed in Cairo time.  
* **Why:** a reason code tied to the lifecycle event (for example FUNDS\_HELD, REFUND\_BILLER\_REFUSED, COMMISSION\_CREDIT, WALLET\_TOPUP), plus the payment reference (where one exists) and the ledger entry ID, and free text where a human initiated the action.  
* \- Every PAYMENT\_HOLD state mutation (creation or release) and every settled LEDGER\_ENTRY has a linked record in the append-only Audit Log (FR-25), written in the same atomic database transaction as the money movement. If the audit write fails, the money movement is rolled back.  
* Audit records are append-only, enforced at database level (the application has no UPDATE or DELETE permission), and retained for at least 5 years (configurable).  
* Tamper-evidence such as hash chaining is out of scope.

**Measurement:** the number of ledger entries without a complete audit record (who, when, and why all present) must be **0**.

**Verification:** an automated integrity check compares ledger entries to audit records. It runs as an integration test in CI and nightly in production alongside reconciliation, and any non-zero result fails the build or raises an alert.

**Acceptance Criteria:**

1. **Given** any money movement of any listed type, **When** it is committed, **Then** a linked audit record with who, when, and why exists.  
2. **Given** the audit record cannot be written, **When** a money movement is attempted, **Then** the whole transaction is rolled back and no ledger entry is created.  
3. **Given** the application database user, **When** it attempts to update or delete an audit record, **Then** the operation is denied.  
4. **Given** the integrity check runs, **When** it finds a ledger entry without a complete audit record, **Then** the CI build fails (or an alert is raised in production).

**NFR ID: NFR-06:**  
**Name:** Testability of Domain Logic  
**Category:** Testability / Quality  
**Priority:** Must  
**Requirement:** The domain logic must reach at least 70% line coverage, measured in CI, and the critical and hard-case rules must each be proven by automated tests.

**Scope:** "Domain logic" means the business layer: fee calculation, commission, limits, velocity, the payment state machine, ledger and wallet operations, idempotency, and notification retry rules. Controllers and DTOs, configuration classes, repositories, biller adapters and mocks, and generated code are excluded.

**Details:**

* \- Coverage is the aggregate line coverage of the domain packages, measured by an automated code coverage tool in the CI pipeline. The build fails below 70%. There is no per-class minimum and no separate threshold for new code.  
* Unit and integration tests both count, and their results are combined into one report.  
* Beyond the percentage, each of the following must have at least one dedicated automated test:  
  * concurrency (no negative balance)  
  * idempotency  
  * the Unknown no-auto-refund rule  
  * **all hard cases in section 2.7:**  
    * duplicate request  
    * 10-second biller timeout  
    * biller refusal and refund  
    * concurrent payments  
    * SMS failure  
    * duplicate TopUpNet callback  
    * settlement file mismatch  
    * adding a new biller

**Measurement:** aggregate domain line coverage of **at least 70%**, and **every** rule listed above covered by at least one passing automated test.

**Verification:** the CI pipeline runs all tests and produces the coverage report on every build. The build fails if coverage is below 70% or any of the listed tests is missing or failing.

**Acceptance Criteria:**

1. **Given** a build runs in CI, **When** domain line coverage is below 70%, **Then** the build fails.  
2. **Given** a duplicate request with the same idempotency key, **When** the test runs, **Then** it asserts the original result is returned with no second charge.  
3. **Given** a biller that does not respond within 10 seconds, **When** the test runs, **Then** it asserts the payment moves to Unknown and is not refunded automatically.  
4. **Given** a biller refusal, **When** the test runs, **Then** it asserts Failed → Refunded and the hold is released.  
5. **Given** concurrent payments from the same wallet, **When** the test runs, **Then** it asserts the balance never goes negative.  
6. **Given** a failed SMS, **When** the test runs, **Then** it asserts 3 retries, a final Undelivered status, and no effect on the payment.  
7. **Given** a duplicate TopUpNet callback, **When** the test runs, **Then** it asserts it is ignored and nothing is credited twice.  
8. **Given** a settlement file that does not match PayLink's records, **When** the test runs, **Then** it asserts the mismatch is detected and reported, and no ledger entry is created or changed automatically.  
9. **Given** a new test biller adapter, **When** it is added through the biller interface and configuration, **Then** a payment runs through the full lifecycle without changes to core domain code.

## **System Design Decisions & Assumptions:**

This document summarizes the core architectural decisions and operational assumptions adopted across the PayLink backend design (User Stories, NFRs, ER Diagram, Use Case Diagram, Class Diagram, State Machine, and Sequence Diagrams) to ensure full consistency across all Phase 1 deliverables.

### **1\. Architectural & Technical Decisions**

* Unified Financial Accounts (**Wallet** vs. **POS Terminal**):  
  * Customers and Shop Agents do not share the same account type. FinancialAccount is modeled as an abstract base entity specialized into **Wallet** (owned 1:1 by a Customer) and **POSTerminal** (operated by an **Agent**).  
  * Customer payments deduct from their personal EGP wallet, whereas walk-in customer payments initiated by an agent deduct from the agent's pre-funded **POSTerminal** float and credit the 40% commission back to that same terminal.  
* Dynamic Balance Calculation & Ledger Immutability (**FR-5** / **US-06**):  
  * No mutable balance columns (**availableBalance** or **heldBalance**) are stored in the database.  
  * Spendable funds are calculated dynamically in real time using the formula:  
  * Available Balance \= (Sum of Credit Ledger Entries \-Sum of Settled Debit Ledger Entries) \- Active Holds  
      
  * Committed ledger entries cannot be edited or deleted. Any human or system error is fixed solely by an authorized Admin or Support employee appending an offsetting **REVERSAL** entry linked to the original entry ID.  
* Separation of Fund Holds from Settled Ledger Entries:  
  * Fund reservations (**Initiated** → **FundsHeld**) are tracked in a dedicated **PAYMENT\_HOLD** table (**ACTIVE**, **CAPTURED**, **RELEASED**) rather than in **LEDGER\_ENTRY**.  
  * **LEDGER\_ENTRY** records only finalized money movements (**TOP\_UP**, **BILL\_PAYMENT**, **SERVICE\_FEE**, **AGENT\_COMMISSION**, **REFUND**, and **REVERSAL**) once a payment is confirmed **Completed** or topped up.  
* Exact Decimal Arithmetic (**HALF\_UP**):  
  * All monetary values are stored and calculated using fixed-point decimal representation (**DECIMAL(12,2)**) rather than floating-point numbers to prevent precision drift.  
  * User-entered amounts with more than 2 decimal places are rejected, while system-calculated percentages (such as the 1.5% TopUpNet fee and 40% agent commission) are rounded to 2 decimal places using **HALF\_UP**.  
* Idempotency & Per-Account Concurrency Locking (**NFR-01**):  
  * Every financial request requires a unique **idempotency\_key** scoped per **(account\_id, idempotency\_key)**, and asynchronous biller callbacks are deduplicated using a unique **biller\_callback\_id**.  
  * Outgoing debit and hold checks are serialized using an atomic lock per wallet or POS terminal so concurrent requests can never push the hold-adjusted available balance below **0.00 EGP**.  
* Two-Tier Independent Account Blocking (**US-19** & **US-21**):  
  * Manual blocks (**is\_manually\_blocked**) applied by Support and automatic 10-minute velocity blocks (**velocity\_blocked\_until**, triggered after more than 5 payment attempts within 60 seconds) are stored as two independent flags on the **USER** entity.  
  * When a 10-minute velocity block expires, any active manual block remains intact. Conversely, a Support unblock clears both flags and resets the velocity attempt counter.  
* Atomic Transactional Audit Logging (NFR-05 / **FR-25**):  
  * Every money movement (**PAYMENT\_HOLD** change or **LEDGER\_ENTRY** insert) and every privileged Admin/Support action writes an immutable record to **AUDIT\_LOG** inside the same database transaction. If the audit write fails, the entire transaction rolls back.  
* Extensibility via Design Patterns (**NFR-04**):  
  * Adapter Pattern: Isolates each external biller's protocol (**ElectroCo**, **AquaCo**, **TopUpNet**, **NetCo**) so adding or upgrading a biller requires zero changes to core domain logic.  
  * Strategy Pattern: Evaluates per-biller fees (**Fixed**, **Percentage with** **Minimum**, **Tiered**, and **Promo**) dynamically from runtime configuration.  
  * Chain of Responsibility: Executes pre-payment validations in strict order (**Account Status** → **Velocity** → **Single Limit** → **Daily Limit** → **Fraud Rules**), failing fast on the first violation.  
    

### **2\. Business & Operational Assumptions**

* Immediate Customer Onboarding (**US-01**):  
  * Prospective customers aged 16 or older (verified via the birth date encoded in their 14-digit Egyptian National ID) are activated immediately at the **BASIC** tier (**5,000.00 EGP** daily utility bill limit) with a **0.00 EGP** wallet, without requiring OTP verification or manual KYC.  
* Permanent KYC Upgrades & Intra-Day Limit Carryover (**US-02**):  
  * Upgrading from **BASIC** to **VERIFIED** (**30,000.00 EGP** daily limit) requires manual approval by a single authorized administrator (self-review is blocked, and customers are limited to fewer than 3 rejected attempts per day).  
  * Once approved, the **VERIFIED** tier is permanent with no periodic expiration. If upgraded mid-day, any utility bill payments already spent earlier that day count toward the new **30,000.00 EGP** daily limit.

* Daily Limit Scope & Top-Up Rules (**US-04**, **US-05**, **US-18**):  
  * Daily limits (**5,000.00 EGP** for **BASIC** wallets; 30,000.00 EGP for **VERIFIED** wallets and **POS Terminals)** apply strictly to utility bill payments (including both **Completed** and in-flight held payments) and reset daily at **00:00 EET**.  
  * Single transactions must be between **5.00 EGP and 10,000.00 EGP** (inclusive). Wallet top-ups (via simulated card or agent cash-in) carry a **0.00 EGP** fee, earn **0.00 EGP** agent commission, and have no daily count cap or maximum wallet balance cap.  
* Out-of-Band Physical Cash Settlement for Agents (**US-05 & US-17)**:  
  * When an agent deposits cash into a customer's wallet (**US-05)**, physical cash settlement with PayLink occurs out-of-band without deducting from any in-system agent float.  
  * When an agent pays a bill for a walk-in customer **(US-17),** the customer hands cash to the agent outside the system, while the bill \+ fee is deducted from the agent's **POSTerminal** float and the 40% commission is credited upon **Completed.**  
* Timeout & No-Auto-Refund Policy (**US-13 & NFR-03**):  
  * Live biller calls time out after **10 seconds** and transitions to **Unknown.**  
  * **Unknown** payments are never refunded automatically; funds stay held in **PAYMENT\_HOLD** while automated retries run at **1, 5, and 15 minutes**, followed by nightly reconciliation. Refunds (**Failed → Refunded**) occur only after confirmed biller refusal or non-receipt  
* Behavior During Account Blocks (**US-19 & US-21**):  
  * Blocking an account only stops *new* payment initiations and top-ups. Any in-flight payments **(FundsHeld, SentToBiller, Unknown)** continue to settle, refund, or credit agent commissions normally, and blocked users can still log in to view their balances and history. Blocking/unblocking does not send SMS or push alerts.  
* Snapshot Isolation for In-Flight Payments (**US-16 & US-24**):  
  * Only one biller can have an active promotion (**0.00 EGP** fee, **0.00 EGP** agent commission) at any given time.  
  * If an administrator modifies fee rules, limits, or velocity settings at runtime, the new rules apply only to newly initiated requests; in-flight payments finish using the fee snapshot captured at creation.  
* Timezones & Notification Isolation (**NFR-03 & NFR-05**):  
  * All timestamps are stored internally in **UTC** and displayed in Cairo local time (**EET**).  
  * SMS and Push notifications are sent asynchronously on **Completed** and **Refunded** outcomes with up to 3 retries before being marked **Undelivered**. Notification gateway failures never roll back or delay payment settlement.

### 

### 

### 

### 

### 

### 

### 

### 

### **3\. Quick Reference Summary Table**

| Area | Chosen Design / Rule | Rationale |
| :---- | :---- | :---- |
| **Account Model** | **Wallet** (Customer) vs. **POSTerminal** (Agent) | Separates personal customer funds from shop terminal float & commissions. |
| **Balance Storage** | No stored balance fields; computed from ledger & holds | Guarantees 100% auditability and prevents unbacked balance overwrites (**FR-5**). |
| **Fund Holds** | Separate **PAYMENT\_HOLD table (ACTIVE/CAPTURED/RELEASED)** | Keeps **LEDGER\_ENTRY** strictly append-only for finalized financial settlements. |
| **Timed-Out Bills** | **Unknown** state \+ retries (**1, 5, 15 min)** \+ nightly check | Prevents double-spending or premature refunds when biller status is uncertain. |
| **Blocking Rules** | Separate **is\_manually\_blocked & velocity\_blocked\_until** | Ensures an expiring 10-min velocity block never overrides a Support block. |
| **Timestamps** | Stored in **UTC,** displayed & reset daily at **00:00 EET** | Eliminates timezone ambiguity while matching local Egyptian business days. |
| **Extensibility** | **Adapter** (Billers), **Strategy** (Fees), **Chain** (Checks) | Enables adding billers or changing rules without touching core payment logic. |

