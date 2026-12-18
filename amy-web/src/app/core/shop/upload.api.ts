import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';

export const IMAGE_ACCEPT = 'image/jpeg,image/png,image/webp';
export const MAX_IMAGE_BYTES = 8 * 1024 * 1024;

export interface UploadedImage {
  id: string;
  /** The public address of the photo: put it in imageUrls. */
  url: string;
  name: string;
}

/** Sends a photo to the API (stored in MongoDB) and gets back its address. */
@Injectable({ providedIn: 'root' })
export class UploadApi {
  private readonly http = inject(HttpClient);

  /** Throws a friendly Error for a wrong type or a too-big file before sending anything. */
  async image(file: File): Promise<UploadedImage> {
    if (!IMAGE_ACCEPT.split(',').includes(file.type)) throw new Error(`“${file.name}” is not a JPG, PNG or WebP photo.`);
    if (file.size > MAX_IMAGE_BYTES) throw new Error(`“${file.name}” is bigger than 8 MB.`);
    const form = new FormData();
    form.append('file', file);
    return firstValueFrom(this.http.post<UploadedImage>(`${environment.apiUrl}/files`, form));
  }
}
