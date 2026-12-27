import { apiClient } from './client';
import type {
  AllocateResourceRequest,
  AuditLogResponse,
  AuthResponse,
  CreateDisasterRequest,
  CreateDistressRequest,
  CreateRescueTeamRequest,
  CreateResourceRequest,
  CreateShelterRequest,
  CreateUserRequest,
  CycloneInsightRequest,
  CycloneInsightResponse,
  CyclonePredictionRequest,
  CyclonePredictionResponse,
  DisasterResponse,
  DisasterStatus,
  DispatchRescueRequest,
  DistressResponse,
  DistressStatus,
  EvacueeResponse,
  LoginRequest,
  MissionStatus,
  NotificationResponse,
  NotificationType,
  OperationalAnalyticsResponse,
  RegisterEvacueeRequest,
  RegisterRequest,
  RescueMissionResponse,
  RescueTeamResponse,
  RescueTeamStatus,
  ResourceAllocationResponse,
  ResourceCategory,
  ResourceResponse,
  RestockResourceRequest,
  SeverityLevel,
  ShelterResponse,
  ShelterStatus,
  UpdateDisasterStatusRequest,
  UpdateDistressStatusRequest,
  UpdateEvacueeTreatmentRequest,
  UpdateMissionStatusRequest,
  UpdateRescueTeamStatusRequest,
  UpdateShelterStatusRequest,
  UrgencyLevel,
  UserSummary,
} from '../types/api';

function cleanParams<T extends Record<string, unknown>>(params?: T): Record<string, unknown> | undefined {
  if (!params) {
    return undefined;
  }
  const cleaned: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      cleaned[key] = value;
    }
  }
  return Object.keys(cleaned).length > 0 ? cleaned : undefined;
}

// 1. AuthController (/api/auth)
export const authApi = {
  async register(request: RegisterRequest): Promise<AuthResponse> {
    const { data } = await apiClient.post<AuthResponse>('/api/auth/register', request);
    return data;
  },

  async login(request: LoginRequest): Promise<AuthResponse> {
    const { data } = await apiClient.post<AuthResponse>('/api/auth/login', request);
    return data;
  },

  async createUser(request: CreateUserRequest): Promise<UserSummary> {
    const { data } = await apiClient.post<UserSummary>('/api/auth/users', request);
    return data;
  },

  async me(): Promise<UserSummary> {
    const { data } = await apiClient.get<UserSummary>('/api/auth/me');
    return data;
  },
};

// 2. CyclonePredictionController (/api/ai/cyclone-prediction)
export const cycloneApi = {
  async predict(request: CyclonePredictionRequest): Promise<CyclonePredictionResponse> {
    const { data } = await apiClient.post<CyclonePredictionResponse>(
      '/api/ai/cyclone-prediction',
      request,
    );
    return data;
  },

  async getActive(region?: string): Promise<CyclonePredictionResponse[]> {
    const { data } = await apiClient.get<CyclonePredictionResponse[]>(
      '/api/ai/cyclone-prediction/active',
      { params: cleanParams({ region }) },
    );
    return data;
  },

  async getHistory(): Promise<CyclonePredictionResponse[]> {
    const { data } = await apiClient.get<CyclonePredictionResponse[]>(
      '/api/ai/cyclone-prediction/history',
    );
    return data;
  },

  async getById(id: number): Promise<CyclonePredictionResponse> {
    const { data } = await apiClient.get<CyclonePredictionResponse>(
      `/api/ai/cyclone-prediction/${id}`,
    );
    return data;
  },

  async deactivate(id: number): Promise<CyclonePredictionResponse> {
    const { data } = await apiClient.patch<CyclonePredictionResponse>(
      `/api/ai/cyclone-prediction/${id}/deactivate`,
    );
    return data;
  },

  async askInsight(request: CycloneInsightRequest): Promise<CycloneInsightResponse> {
    const { data } = await apiClient.post<CycloneInsightResponse>(
      '/api/ai/cyclone-prediction/insights',
      request,
    );
    return data;
  },
};

// 3. DisasterController (/api/disasters)
export const disasterApi = {
  async report(request: CreateDisasterRequest): Promise<DisasterResponse> {
    const { data } = await apiClient.post<DisasterResponse>('/api/disasters', request);
    return data;
  },

  async list(filters?: {
    status?: DisasterStatus;
    severity?: SeverityLevel;
    location?: string;
  }): Promise<DisasterResponse[]> {
    const { data } = await apiClient.get<DisasterResponse[]>('/api/disasters', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getById(id: number): Promise<DisasterResponse> {
    const { data } = await apiClient.get<DisasterResponse>(`/api/disasters/${id}`);
    return data;
  },

  async updateStatus(id: number, request: UpdateDisasterStatusRequest): Promise<DisasterResponse> {
    const { data } = await apiClient.patch<DisasterResponse>(`/api/disasters/${id}/status`, request);
    return data;
  },
};

// 4. DistressRequestController (/api/distress-requests)
export const distressApi = {
  async submit(request: CreateDistressRequest): Promise<DistressResponse> {
    const { data } = await apiClient.post<DistressResponse>('/api/distress-requests', request);
    return data;
  },

  async list(filters?: {
    status?: DistressStatus;
    flaggedImmediate?: boolean;
    location?: string;
  }): Promise<DistressResponse[]> {
    const { data } = await apiClient.get<DistressResponse[]>('/api/distress-requests', {
      params: cleanParams(filters),
    });
    return data;
  },

  async listPending(): Promise<DistressResponse[]> {
    const { data } = await apiClient.get<DistressResponse[]>('/api/distress-requests/pending');
    return data;
  },

  async listMy(): Promise<DistressResponse[]> {
    const { data } = await apiClient.get<DistressResponse[]>('/api/distress-requests/my');
    return data;
  },

  async getById(id: number): Promise<DistressResponse> {
    const { data } = await apiClient.get<DistressResponse>(`/api/distress-requests/${id}`);
    return data;
  },

  async updateStatus(id: number, request: UpdateDistressStatusRequest): Promise<DistressResponse> {
    const { data } = await apiClient.patch<DistressResponse>(
      `/api/distress-requests/${id}/status`,
      request,
    );
    return data;
  },
};

// 5. RescueController (/api/rescue)
export const rescueApi = {
  async createTeam(request: CreateRescueTeamRequest): Promise<RescueTeamResponse> {
    const { data } = await apiClient.post<RescueTeamResponse>('/api/rescue/teams', request);
    return data;
  },

  async listTeams(status?: RescueTeamStatus): Promise<RescueTeamResponse[]> {
    const { data } = await apiClient.get<RescueTeamResponse[]>('/api/rescue/teams', {
      params: cleanParams({ status }),
    });
    return data;
  },

  async getTeam(id: number): Promise<RescueTeamResponse> {
    const { data } = await apiClient.get<RescueTeamResponse>(`/api/rescue/teams/${id}`);
    return data;
  },

  async updateTeamStatus(
    id: number,
    request: UpdateRescueTeamStatusRequest,
  ): Promise<RescueTeamResponse> {
    const { data } = await apiClient.patch<RescueTeamResponse>(
      `/api/rescue/teams/${id}/status`,
      request,
    );
    return data;
  },

  async dispatch(request: DispatchRescueRequest): Promise<RescueMissionResponse> {
    const { data } = await apiClient.post<RescueMissionResponse>('/api/rescue/dispatch', request);
    return data;
  },

  async listMissions(filters?: {
    status?: MissionStatus;
    teamId?: number;
  }): Promise<RescueMissionResponse[]> {
    const { data } = await apiClient.get<RescueMissionResponse[]>('/api/rescue/missions', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getMission(id: number): Promise<RescueMissionResponse> {
    const { data } = await apiClient.get<RescueMissionResponse>(`/api/rescue/missions/${id}`);
    return data;
  },

  async updateMissionStatus(
    missionId: number,
    request: UpdateMissionStatusRequest,
  ): Promise<RescueMissionResponse> {
    const { data } = await apiClient.patch<RescueMissionResponse>(
      `/api/rescue/missions/${missionId}/status`,
      request,
    );
    return data;
  },
};

// 6. ResourceController (/api/resources)
export const resourceApi = {
  async create(request: CreateResourceRequest): Promise<ResourceResponse> {
    const { data } = await apiClient.post<ResourceResponse>('/api/resources', request);
    return data;
  },

  async list(filters?: {
    category?: ResourceCategory;
    lowStockOnly?: boolean;
  }): Promise<ResourceResponse[]> {
    const { data } = await apiClient.get<ResourceResponse[]>('/api/resources', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getById(id: number): Promise<ResourceResponse> {
    const { data } = await apiClient.get<ResourceResponse>(`/api/resources/${id}`);
    return data;
  },

  async restock(id: number, request: RestockResourceRequest): Promise<ResourceResponse> {
    const { data } = await apiClient.patch<ResourceResponse>(`/api/resources/${id}/restock`, request);
    return data;
  },

  async allocate(request: AllocateResourceRequest): Promise<ResourceAllocationResponse> {
    const { data } = await apiClient.post<ResourceAllocationResponse>(
      '/api/resources/allocate',
      request,
    );
    return data;
  },

  async listAllocations(shelterId?: number): Promise<ResourceAllocationResponse[]> {
    const { data } = await apiClient.get<ResourceAllocationResponse[]>(
      '/api/resources/allocations',
      { params: cleanParams({ shelterId }) },
    );
    return data;
  },
};

// 7. ShelterController (/api/shelters)
export const shelterApi = {
  async create(request: CreateShelterRequest): Promise<ShelterResponse> {
    const { data } = await apiClient.post<ShelterResponse>('/api/shelters', request);
    return data;
  },

  async list(filters?: {
    status?: ShelterStatus;
    location?: string;
  }): Promise<ShelterResponse[]> {
    const { data } = await apiClient.get<ShelterResponse[]>('/api/shelters', {
      params: cleanParams(filters),
    });
    return data;
  },

  async getById(id: number): Promise<ShelterResponse> {
    const { data } = await apiClient.get<ShelterResponse>(`/api/shelters/${id}`);
    return data;
  },

  async updateStatus(id: number, request: UpdateShelterStatusRequest): Promise<ShelterResponse> {
    const { data } = await apiClient.patch<ShelterResponse>(`/api/shelters/${id}/status`, request);
    return data;
  },

  async registerEvacuee(
    shelterId: number,
    request: RegisterEvacueeRequest,
  ): Promise<EvacueeResponse> {
    const { data } = await apiClient.post<EvacueeResponse>(
      `/api/shelters/${shelterId}/evacuees`,
      request,
    );
    return data;
  },

  async listEvacueesByShelter(shelterId: number): Promise<EvacueeResponse[]> {
    const { data } = await apiClient.get<EvacueeResponse[]>(`/api/shelters/${shelterId}/evacuees`);
    return data;
  },

  async listAllEvacuees(urgency?: UrgencyLevel): Promise<EvacueeResponse[]> {
    const { data } = await apiClient.get<EvacueeResponse[]>('/api/shelters/evacuees', {
      params: cleanParams({ urgency }),
    });
    return data;
  },

  async getEvacuee(evacueeId: number): Promise<EvacueeResponse> {
    const { data } = await apiClient.get<EvacueeResponse>(`/api/shelters/evacuees/${evacueeId}`);
    return data;
  },

  async updateEvacueeTreatment(
    evacueeId: number,
    request: UpdateEvacueeTreatmentRequest,
  ): Promise<EvacueeResponse> {
    const { data } = await apiClient.patch<EvacueeResponse>(
      `/api/shelters/evacuees/${evacueeId}/treatment`,
      request,
    );
    return data;
  },

  async checkoutEvacuee(evacueeId: number): Promise<EvacueeResponse> {
    const { data } = await apiClient.post<EvacueeResponse>(
      `/api/shelters/evacuees/${evacueeId}/checkout`,
    );
    return data;
  },
};

// 8. NotificationController (/api/notifications)
export const notificationApi = {
  async listAll(type?: NotificationType): Promise<NotificationResponse[]> {
    const { data } = await apiClient.get<NotificationResponse[]>('/api/notifications', {
      params: cleanParams({ type }),
    });
    return data;
  },

  async listMyRole(): Promise<NotificationResponse[]> {
    const { data } = await apiClient.get<NotificationResponse[]>('/api/notifications/my-role');
    return data;
  },
};

// 9. AnalyticsController (/api/analytics)
export const analyticsApi = {
  async getSummary(): Promise<OperationalAnalyticsResponse> {
    const { data } = await apiClient.get<OperationalAnalyticsResponse>('/api/analytics/summary');
    return data;
  },
};

// 10. AuditLogController (/api/audit-logs)
export const auditApi = {
  async listLogs(entityType?: string): Promise<AuditLogResponse[]> {
    const { data } = await apiClient.get<AuditLogResponse[]>('/api/audit-logs', {
      params: cleanParams({ entityType }),
    });
    return data;
  },
};
