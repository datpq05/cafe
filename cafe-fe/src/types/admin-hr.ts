export interface LeaveRequest {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  fromDate: string;
  toDate: string;
  kind: string;
  reason: string | null;
  status: string;
  decidedBy: number | null;
  createdAt: string;
}

export interface SwapRequest {
  id: number;
  assignmentId: number;
  workDate: string;
  templateCode: string;
  startsAt: string;
  endsAt: string;
  requestedBy: number;
  requestedByName: string;
  swapWith: number;
  swapWithName: string;
  status: string;
  decidedBy: number | null;
  createdAt: string;
}

export interface CopyWeekResponse {
  copiedCount: number;
  skipped: { employeeId: number; employeeCode: string; employeeName: string; workDate: string; templateCode: string; reason: string }[];
}

export interface EmployeeDetail {
  id: number; code: string; fullName: string; phone: string | null; email: string | null;
  position: string; employmentType: 'FULL_TIME' | 'PART_TIME'; status: string;
  username: string; hasInsurance: boolean; hiredOn: string; terminatedOn: string | null;
  mustChangePassword: boolean; roles: { id: number; code: string; name: string }[];
  temporaryPassword: string | null;
}
export interface EmployeeUpdate {
  fullName: string; phone: string; email: string; position: string;
  employmentType: 'FULL_TIME' | 'PART_TIME'; hasInsurance: boolean; roleIds: number[];
}
export interface EmployeeCreate extends EmployeeUpdate {
  code: string; hiredOn: string; username: string;
}
export interface Compensation {
  id: number; employeeId: number; validFrom: string; validTo: string | null;
  payType: 'MONTHLY' | 'HOURLY' | 'PER_SHIFT'; amount: number; standardDays: number | null; allowance: number;
}
export type CompensationInput = Pick<Compensation, 'validFrom' | 'payType' | 'amount' | 'standardDays' | 'allowance'>;
export interface ShiftTemplateInput {
  code: string; name: string; startTime: string; endTime: string; minStaff: Record<string, number>;
}
export interface ShiftTemplateDetail extends ShiftTemplateInput { id: number }
export interface AdvanceInput {
  fund: 'CASH' | 'BANK'; amount: number; cashShiftId: number | null; register: string | null; note: string;
}
export interface AdvanceRequest {
  id: number; employeeId: number; amount: number; reason: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED'; createdAt: string;
  reviewedBy: number | null; reviewedAt: string | null;
  rejectionReason: string | null; cashTransactionId: number | null;
}
export interface AdvancePage { items: AdvanceRequest[]; page: number; size: number; total: number }
