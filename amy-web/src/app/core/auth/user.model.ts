/** Mirrors what the API sends back from GET /api/v1/users/me (see amy-express user.model.ts). */
export type Role = 'client' | 'designer' | 'atelier' | 'admin';
export type UserStatus = 'active' | 'pending' | 'rejected' | 'suspended' | 'closed';

export interface AmyUser {
  id: string;
  email: string;
  name: string;
  phone?: string;
  avatarUrl?: string;
  role: Role;
  status: UserStatus;
  rejectionReason?: string;
  designerProfile?: {
    studioName?: string;
    tagline?: string;
    bio?: string;
    city?: string;
    specialties: string[];
    hourlyRateCents?: number;
    yearsOfPractice?: number;
    languages?: string[];
    formats?: 'both' | 'video' | 'in_person';
    portfolio?: PortfolioItem[];
    ratingAvg: number;
    ratingCount: number;
  };
  atelierProfile?: {
    shopName?: string;
    description?: string;
    city?: string;
    foundedYear?: number;
    craftspeople?: number;
    shipsTo?: string;
    returnsPolicy?: string;
    leadTime?: string;
    ratingAvg: number;
    ratingCount: number;
  };
  /** Only for designers and ateliers: the proof they sent with their application. */
  verification?: Verification;
  createdAt: string;
}

export type DocumentKind = 'id' | 'business' | 'work' | 'other';

export interface VerificationDocument {
  _id: string;
  /** The id of the file; open it with VerificationApi.open(). */
  file: string;
  name: string;
  kind: DocumentKind;
  contentType?: string;
  size?: number;
  uploadedAt: string;
}

export interface Verification {
  documents: VerificationDocument[];
  submittedAt?: string;
  /** What the admin asked for ("Please add your business registration"). */
  infoRequest?: string;
  infoRequestedAt?: string;
}

export interface RegisterRequest {
  name: string;
  role: 'client' | 'designer' | 'atelier';
  phone?: string;
  designerProfile?: { bio?: string; city?: string; specialties?: string[]; studioName?: string };
  atelierProfile?: { shopName?: string; description?: string; city?: string };
}

/** The error shape every API error uses: { error: { status, code, message, details? } } */
export interface ApiError {
  error: { status: number; code: string; message: string; details?: { field: string; message: string }[] };
}

export interface PortfolioItem {
  _id: string;
  title: string;
  description?: string;
  imageUrls: string[];
  createdAt?: string;
}
