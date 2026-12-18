// Settings for the website.
//
// The Firebase "config" below is PUBLIC on purpose: every website that uses Firebase
// ships it to the browser. It only says WHICH Firebase project to talk to.
// Security comes from Firebase Auth rules and from our API checking every token.
export const environment = {
  apiUrl: '/api/v1', // the dev proxy (proxy.conf.json) forwards /api to Express on :8090
  firebase: {
    apiKey: 'AIzaSyBhBHXv-uPFQlWxLAtMtyeVXRCdFe-fgAc',
    authDomain: 'maison-8a11f.firebaseapp.com',
    projectId: 'maison-8a11f',
    storageBucket: 'maison-8a11f.firebasestorage.app',
    messagingSenderId: '5736101539',
    appId: '1:5736101539:web:16aa3dececc36cd5dcb116',
  },
};
