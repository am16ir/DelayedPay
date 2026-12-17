package com.DelayedPay.DelayedPay.billerintegration.adapters;

import com.DelayedPay.DelayedPay.billerintegration.BillNotFoundException;
import com.DelayedPay.DelayedPay.billerintegration.config.BillerClientProperties;
import com.DelayedPay.DelayedPay.shared.dto.BillInquiryResult;
import com.DelayedPay.DelayedPay.shared.dto.BillerCallbackPayload;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentRequest;
import com.DelayedPay.DelayedPay.shared.dto.BillerPaymentResponse;
import com.DelayedPay.DelayedPay.shared.interfaces.BillerAdapter;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

@Component("AQUACO")
public class AquaCoAdapter implements BillerAdapter {

  private static final String BILLER_CODE = "AQUACO";

  private final RestClient restClient;
  private final String baseUrl;

  public AquaCoAdapter(RestClient billerRestClient, BillerClientProperties properties) {
    this.restClient = billerRestClient;
    this.baseUrl = properties.aquaco().baseUrl();
  }

  @Override
  public BillInquiryResult inquire(String billRef) {
    String soapRequest =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
          <soap:Body>
            <GetWaterBillRequest>
              <AccountCode>%s</AccountCode>
            </GetWaterBillRequest>
          </soap:Body>
        </soap:Envelope>
        """
            .formatted(escapeXml(billRef));

    try {
      String xmlResponse =
          restClient
              .post()
              .uri(baseUrl + "/ws/aquaco")
              .contentType(MediaType.TEXT_XML)
              .accept(MediaType.TEXT_XML)
              .body(soapRequest)
              .retrieve()
              .body(String.class);

      Document doc = parseXml(xmlResponse);
      String accountCode = getTagValue(doc, "AccountCode");
      BigDecimal dueValue = new BigDecimal(getTagValue(doc, "DueValue"));
      String billStatus = getTagValue(doc, "BillStatus");

      return new BillInquiryResult(
          BILLER_CODE, accountCode, dueValue, null, "OPEN".equalsIgnoreCase(billStatus));

    } catch (HttpClientErrorException e) {
      if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
        throw new BillNotFoundException(
            BILLER_CODE, billRef, "Water subscription account not found: " + billRef);
      }
      throw e;
    } catch (RestClientException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalStateException("Failed to parse AquaCo SOAP inquiry response", e);
    }
  }

  @Override
  public BillerPaymentResponse submit(BillerPaymentRequest request) {
    String soapRequest =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
          <soap:Body>
            <PayWaterBillRequest>
              <AccountCode>%s</AccountCode>
              <PaymentValue>%s</PaymentValue>
              <ClientCorrelationId>%s</ClientCorrelationId>
            </PayWaterBillRequest>
          </soap:Body>
        </soap:Envelope>
        """
            .formatted(
                escapeXml(request.billRef()),
                request.amount().toPlainString(),
                escapeXml(request.paymentReference()));

    try {
      String xmlResponse =
          restClient
              .post()
              .uri(baseUrl + "/ws/aquaco")
              .contentType(MediaType.TEXT_XML)
              .accept(MediaType.TEXT_XML)
              .body(soapRequest)
              .retrieve()
              .body(String.class);

      Document doc = parseXml(xmlResponse);
      String paymentStatus = getTagValue(doc, "PaymentStatus");
      String receiptNo = getTagValue(doc, "WaterReceiptNo");

      if ("SETTLED".equalsIgnoreCase(paymentStatus)) {
        return new BillerPaymentResponse("COMPLETED", receiptNo, null, null);
      }

      return new BillerPaymentResponse(
          "UNKNOWN", null, "UNEXPECTED_SOAP_STATUS", "Unexpected AquaCo status: " + paymentStatus);

    } catch (HttpClientErrorException e) {
      return parseSoapFault(e);
    } catch (ResourceAccessException e) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, "BILLER_TIMEOUT", "AquaCo did not respond within timeout");
    } catch (RestClientException e) {
      if (isTimeout(e)) {
        return new BillerPaymentResponse(
            "UNKNOWN", null, "BILLER_TIMEOUT", "AquaCo did not respond within timeout");
      }
      return new BillerPaymentResponse(
          "UNKNOWN", null, "BILLER_COMMUNICATION_ERROR", "AquaCo communication error");
    } catch (Exception e) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, "XML_PARSE_ERROR", "Unable to parse AquaCo SOAP response");
    }
  }

  @Override
  public BillerPaymentResponse checkStatus(String paymentReference) {
    String soapRequest =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">
          <soap:Body>
            <GetWaterPaymentStatusRequest>
              <ClientCorrelationId>%s</ClientCorrelationId>
            </GetWaterPaymentStatusRequest>
          </soap:Body>
        </soap:Envelope>
        """
            .formatted(escapeXml(paymentReference));

    try {
      String xmlResponse =
          restClient
              .post()
              .uri(baseUrl + "/ws/aquaco")
              .contentType(MediaType.TEXT_XML)
              .accept(MediaType.TEXT_XML)
              .body(soapRequest)
              .retrieve()
              .body(String.class);

      Document doc = parseXml(xmlResponse);
      String paymentStatus = getTagValue(doc, "PaymentStatus");
      String receiptNo = getTagValue(doc, "WaterReceiptNo");

      if ("SETTLED".equalsIgnoreCase(paymentStatus)) {
        return new BillerPaymentResponse("COMPLETED", receiptNo, null, null);
      }
      if ("FAILED".equalsIgnoreCase(paymentStatus) || "REJECTED".equalsIgnoreCase(paymentStatus)) {
        return new BillerPaymentResponse(
            "FAILED", null, "SOAP_PAYMENT_FAILED", "AquaCo payment failed");
      }
      return new BillerPaymentResponse(
          "UNKNOWN", null, "STATUS_PENDING", "Status: " + paymentStatus);
    } catch (Exception e) {
      return new BillerPaymentResponse(
          "UNKNOWN", null, "STATUS_CHECK_FAILED", "Could not verify AquaCo status");
    }
  }

  @Override
  public BillerPaymentResponse handleCallback(BillerCallbackPayload callback) {
    throw new UnsupportedOperationException("AquaCo is synchronous and does not use callbacks");
  }

  private BillerPaymentResponse parseSoapFault(HttpClientErrorException e) {
    try {
      Document doc = parseXml(e.getResponseBodyAsString());
      String errorCode = getTagValue(doc, "ErrorCode");
      String faultString = getTagValue(doc, "faultstring");
      return new BillerPaymentResponse(
          "FAILED",
          null,
          errorCode.isEmpty() ? "SOAP_FAULT" : errorCode,
          faultString.isEmpty() ? "AquaCo rejected payment" : faultString);
    } catch (Exception ignored) {
      return new BillerPaymentResponse(
          "FAILED", null, "HTTP_" + e.getStatusCode().value(), "AquaCo rejected payment");
    }
  }

  private Document parseXml(String xml) throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setNamespaceAware(true);
    return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
  }

  private String getTagValue(Document doc, String localName) {
    NodeList nodes = doc.getElementsByTagNameNS("*", localName);
    return nodes.getLength() > 0 ? nodes.item(0).getTextContent().trim() : "";
  }

  private String escapeXml(String input) {
    if (input == null) {
      return "";
    }
    return input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }

  private boolean isTimeout(Throwable ex) {
    Throwable current = ex;
    while (current != null) {
      if (current instanceof SocketTimeoutException) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }
}
