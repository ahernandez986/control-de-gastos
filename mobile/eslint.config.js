const { defineConfig } = require('eslint/config');
const expo = require('eslint-config-expo/flat');

module.exports = defineConfig([
  expo,
  { ignores: ['dist/', 'src/api/generated/'] },
  {
    rules: {
      'no-restricted-imports': [
        'error',
        {
          paths: [
            {
              name: 'expo-router',
              importNames: ['useFocusEffect'],
              message: 'It may never run right after signing in. Use src/ui/useWhileFocused.',
            },
          ],
        },
      ],
    },
  },
]);
