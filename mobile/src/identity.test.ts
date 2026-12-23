import { readFileSync, readdirSync } from 'fs';
import { join } from 'path';

import app from '../app.json';
import { identity } from './identity';

const sources = readdirSync(__dirname, { recursive: true, encoding: 'utf8' })
  .filter((file) => /\.tsx?$/.test(file) && !/\.test\.tsx?$/.test(file) && !file.startsWith(join('api', 'generated')))
  .map((file) => ({ file, text: readFileSync(join(__dirname, file), 'utf8') }));

describe('identity', () => {
  it('has the name of app.json', () => {
    expect(identity.name).toBe(app.expo.name);
  });

  it.each([identity.name, identity.summary, ...identity.features.flatMap(({ title, detail }) => [title, detail])])(
    'is the only file that says %s',
    (text) => {
      expect(sources.filter((source) => source.text.includes(text)).map(({ file }) => file)).toEqual(['identity.ts']);
    },
  );
});
