/** 登录请求入参（对齐 LoginRequest）。 */
export interface LoginRequest {
  username: string;
  password: string;
}

/** 当前登录用户（对齐 UserPrincipal）。 */
export interface UserPrincipal {
  id: number;
  username: string;
  realName: string;
  roleCode: string;
  dataScope: string;
}

/** 登录响应（对齐 LoginResponse）。 */
export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserPrincipal;
}
