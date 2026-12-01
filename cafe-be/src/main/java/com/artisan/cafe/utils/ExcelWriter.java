package com.artisan.cafe.utils;

import com.artisan.cafe.dto.response.PayslipResponse;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Xuất bảng lương ra Excel (.xlsx) và vô hiệu hóa công thức (=, +, -, @) ở ô chuỗi. */
public final class ExcelWriter {

    private ExcelWriter() {
    }

    public static byte[] writePayroll(String periodMonth, List<PayslipResponse> payslips) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("BangLuong");
            String[] headers = {
                    "Mã NV", "Họ tên", "Ngày công", "Giờ làm", "Lương công",
                    "Tăng ca", "Phụ cấp", "Thưởng", "Giờ thiếu", "Bảo hiểm",
                    "Thuế TNCN", "Tạm ứng", "Thực nhận", "BH quán đóng"
            };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(safeText(headers[i]));
            }

            long totalBase = 0L;
            long totalOt = 0L;
            long totalAllow = 0L;
            long totalBonus = 0L;
            long totalShort = 0L;
            long totalIns = 0L;
            long totalTax = 0L;
            long totalAdv = 0L;
            long totalNet = 0L;
            long totalOrgIns = 0L;

            int rowIdx = 1;
            for (PayslipResponse p : payslips) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(safeText(p.getEmployeeCode()));
                row.createCell(1).setCellValue(safeText(p.getEmployeeName()));
                row.createCell(2).setCellValue(p.getWorkedDays().toPlainString());
                row.createCell(3).setCellValue(p.getWorkedHours().toPlainString());
                row.createCell(4).setCellValue(p.getBasePay());
                row.createCell(5).setCellValue(p.getOvertimePay());
                row.createCell(6).setCellValue(p.getAllowance());
                row.createCell(7).setCellValue(p.getBonus());
                row.createCell(8).setCellValue(p.getShortTime());
                row.createCell(9).setCellValue(p.getInsurance());
                row.createCell(10).setCellValue(p.getIncomeTax());
                row.createCell(11).setCellValue(p.getAdvance());
                row.createCell(12).setCellValue(p.getNetPay());
                row.createCell(13).setCellValue(p.getEmployerInsurance());

                totalBase += p.getBasePay();
                totalOt += p.getOvertimePay();
                totalAllow += p.getAllowance();
                totalBonus += p.getBonus();
                totalShort += p.getShortTime();
                totalIns += p.getInsurance();
                totalTax += p.getIncomeTax();
                totalAdv += p.getAdvance();
                totalNet += p.getNetPay();
                totalOrgIns += p.getEmployerInsurance();
            }

            Row totalRow = sheet.createRow(rowIdx);
            totalRow.createCell(0).setCellValue("TỔNG (" + safeText(periodMonth) + ")");
            totalRow.createCell(4).setCellValue(totalBase);
            totalRow.createCell(5).setCellValue(totalOt);
            totalRow.createCell(6).setCellValue(totalAllow);
            totalRow.createCell(7).setCellValue(totalBonus);
            totalRow.createCell(8).setCellValue(totalShort);
            totalRow.createCell(9).setCellValue(totalIns);
            totalRow.createCell(10).setCellValue(totalTax);
            totalRow.createCell(11).setCellValue(totalAdv);
            totalRow.createCell(12).setCellValue(totalNet);
            totalRow.createCell(13).setCellValue(totalOrgIns);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không tạo được file Excel bảng lương", e);
        }
    }

    public static byte[] writeTable(String sheetName, List<String> headers, List<List<Object>> rows) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(sheetName == null || sheetName.isBlank() ? "BaoCao" : sheetName);
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                headerRow.createCell(i).setCellValue(safeText(headers.get(i)));
            }
            int rowIdx = 1;
            for (List<Object> rowValues : rows) {
                Row row = sheet.createRow(rowIdx++);
                for (int c = 0; c < rowValues.size(); c++) {
                    Cell cell = row.createCell(c);
                    Object v = rowValues.get(c);
                    if (v == null) {
                        cell.setCellValue("");
                    } else if (v instanceof Long l) {
                        cell.setCellValue(l);
                    } else if (v instanceof Integer iVal) {
                        cell.setCellValue(iVal);
                    } else if (v instanceof BigDecimal bd) {
                        cell.setCellValue(safeText(bd.toPlainString()));
                    } else {
                        cell.setCellValue(safeText(v.toString()));
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không tạo được file Excel báo cáo", e);
        }
    }

    public static String safeText(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        char first = raw.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + raw;
        }
        return raw;
    }
}
