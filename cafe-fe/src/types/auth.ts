import { z } from 'zod';

export const employeeSchema = z.object({
  id: z.number(), code: z.string(), fullName: z.string(), position: z.string().nullable(),
  permissions: z.array(z.string()),
});
export const sessionDetails = z.object({ expiresAt: z.iso.datetime({ offset: true }), employee: employeeSchema });
export const loginResponse = sessionDetails.extend({ accessToken: z.string().min(1) });
export type LoginResponse = z.infer<typeof loginResponse>;
export interface LoginRequest { username: string; password: string }
